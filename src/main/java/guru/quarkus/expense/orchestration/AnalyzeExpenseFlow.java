package guru.quarkus.expense.orchestration;

import dev.langchain4j.data.message.ImageContent;
import guru.quarkus.expense.ai.Planner;
import guru.quarkus.expense.domain.AnalysisRequestedEvent;
import guru.quarkus.expense.domain.Decision;
import guru.quarkus.expense.domain.Expense;
import guru.quarkus.expense.domain.ExpenseDecision;
import guru.quarkus.expense.domain.ReviewerDecisionEvent;
import guru.quarkus.expense.infra.AmazonS3Service;
import io.quarkiverse.flow.Flow;
import io.quarkiverse.flow.dsl.FlowWorkflowBuilder;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.serverlessworkflow.api.types.FlowDirectiveEnum;
import io.serverlessworkflow.api.types.Workflow;
import io.serverlessworkflow.impl.WorkflowError;
import io.serverlessworkflow.impl.WorkflowException;
import io.serverlessworkflow.impl.WorkflowModel;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.time.Instant;
import java.util.Base64;
import java.util.Objects;

import static io.quarkiverse.flow.dsl.FlowDSL.consumed;
import static io.quarkiverse.flow.dsl.FlowDSL.function;
import static io.quarkiverse.flow.dsl.FlowDSL.listen;
import static io.quarkiverse.flow.dsl.FlowDSL.on;
import static io.quarkiverse.flow.dsl.FlowDSL.one;
import static io.quarkiverse.flow.dsl.FlowDSL.switchWhenOrElse;
import static io.quarkiverse.flow.dsl.FlowDSL.toOne;
import static io.serverlessworkflow.impl.WorkflowError.error;

@ApplicationScoped
public class AnalyzeExpenseFlow extends Flow {

    final Planner planner;


    final AmazonS3Service amazonS3Service;

    @Inject
    public AnalyzeExpenseFlow(Planner planner,
                              AmazonS3Service amazonS3Service) {
        this.planner = planner;
        this.amazonS3Service = amazonS3Service;
    }

    @Override
    public Workflow descriptor() {
        return FlowWorkflowBuilder
                .workflow("analyzeExpense", "expenseFlow", "0.1.0")
                .schedule(on(one(AnalysisRequestedEvent.CE_TYPE)))// guru.quarkus.expense.analysis.requested
                .inputFrom(".[0].data") // JQ
                .tasks(

                        function("analyzeByAgents", (AnalysisRequestedEvent e) -> {
                            // Send the image inline: Gemini cannot reach a localhost (LocalStack) URL
                            AmazonS3Service.StoredObject receipt = amazonS3Service.download(e.attachmentLocation());
                            ImageContent receiptImage = ImageContent.from(
                                    Base64.getEncoder().encodeToString(receipt.content()),
                                    receipt.contentType(),
                                    ImageContent.DetailLevel.HIGH);

                            // task
                            ExpenseDecision decision = planner.analyze(receiptImage, e).toExpenseDecision(Instant.now());

                            return new AnalysisResult(e.expenseID(), decision);
                        }),
                        function("handleLlmDecision", (AnalysisResult result) -> {
                            Log.infov("Final decision is: {0}", result.decision());
                            QuarkusTransaction.requiringNew().run(() -> {
                                Expense expense = Expense.findById(result.expenseID());
                                expense.addDecision(result.decision);
                            });
                            return result;
                        }),
                        switchWhenOrElse("route", (AnalysisResult result) ->
                                result.decision.decision() == Decision.REVIEW, "callReviewer", "updateExpense"),

                        function("callReviewer", AnalyzeExpenseFlow::updateExpenseWithAnalysisResult),
                        // only the event for this instance's expense resumes it
                        listen("waitHuman", toOne(consumed(ReviewerDecisionEvent.CE_TYPE)
                                .dataAs(ReviewerDecisionEvent.class, (event, workflow, task) ->
                                        Objects.equals(event.expenseID(), expenseIDOf(task.rawInput()))))),
                        function("handleHumanDecision", (ReviewerDecisionEvent event) -> {
                            QuarkusTransaction.requiringNew().run(() -> {
                                Expense expense = Expense.<Expense>findByIdOptional(event.expenseID()).orElseThrow(
                                        () -> new WorkflowException(expenseIDError(event.expenseID()))
                                );
                                // add review from human
                                expense.addReviewerDecision(event.expenseDecision());
                                expense.persist();
                            });
                            return event;
                        }).then(FlowDirectiveEnum.END),
                        function("updateExpense", AnalyzeExpenseFlow::updateExpenseWithAnalysisResult)
                )
                .build();
    }

    private static AnalysisResult updateExpenseWithAnalysisResult(AnalysisResult result) {
        QuarkusTransaction.requiringNew()
                .run(() -> {
                    Expense expense = Expense.<Expense>findByIdOptional(result.expenseID()).orElseThrow(() -> new WorkflowException(expenseIDError(result.expenseID())));
                    expense.addDecision(result.decision);
                    expense.persist();
                });
        return result;
    }

    // The waiting task's input is an AnalysisResult, or a Map once the instance is restored from the database
    private static Long expenseIDOf(WorkflowModel input) {
        if (input.asJavaObject() instanceof AnalysisResult result) {
            return result.expenseID();
        }
        return input.asMap()
                .map(fields -> fields.get("expenseID"))
                .map(id -> ((Number) id).longValue())
                .orElse(null);
    }

    private static WorkflowError expenseIDError(Long expenseID) {
        return error(
                "Expense #" + expenseID + " not found — cannot record the reviewer's decision. "
                        + "It may have been deleted after the review was submitted.", 404).build();
    }

    private record AnalysisResult(Long expenseID, ExpenseDecision decision) {
    }
}
