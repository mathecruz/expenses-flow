package guru.quarkus.expense.orchestration;

import static io.quarkiverse.flow.dsl.FlowDSL.consumed;
import static io.quarkiverse.flow.dsl.FlowDSL.function;
import static io.quarkiverse.flow.dsl.FlowDSL.listen;
import static io.quarkiverse.flow.dsl.FlowDSL.on;
import static io.quarkiverse.flow.dsl.FlowDSL.one;
import static io.quarkiverse.flow.dsl.FlowDSL.switchWhenOrElse;
import static io.quarkiverse.flow.dsl.FlowDSL.toOne;
import static io.serverlessworkflow.impl.WorkflowError.error;

import java.time.Instant;
import java.util.Base64;
import java.util.Objects;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import dev.langchain4j.data.message.ImageContent;
import guru.quarkus.expense.domain.expense.Decision;
import guru.quarkus.expense.domain.expense.Expense;
import guru.quarkus.expense.domain.expense.ExpenseDecision;
import guru.quarkus.expense.infra.AmazonS3Service;
import guru.quarkus.expense.infra.ai.Planner;
import guru.quarkus.expense.orchestration.events.AnalysisRequestedEvent;
import guru.quarkus.expense.orchestration.events.ReviewerDecisionEvent;
import io.quarkiverse.flow.Flow;
import io.quarkiverse.flow.dsl.FlowWorkflowBuilder;
import io.quarkiverse.flow.dsl.types.FilterPredicate;
import io.quarkiverse.flow.dsl.types.SerializableFunction;
import io.quarkus.logging.Log;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.serverlessworkflow.api.types.FlowDirectiveEnum;
import io.serverlessworkflow.api.types.Workflow;
import io.serverlessworkflow.impl.WorkflowError;
import io.serverlessworkflow.impl.WorkflowException;
import io.serverlessworkflow.impl.WorkflowModel;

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
                .inputFrom(".[0].data")
                .tasks(
                        function("analyzeByAgents", analyzeByAgents()),
                        function("handleLlmDecision", handleLlmDecision()),
                        switchWhenOrElse("route", (AnalysisResult result) -> result.decision.decision() == Decision.REVIEW,
                                "callReviewer", "updateExpense"),
                        function("callReviewer", updateExpenseWithAnalysisResult()),
                        listen("waitHuman", toOne(consumed(ReviewerDecisionEvent.CE_TYPE) // guru.quarkus.expense.reviewer.decision
                                .dataAs(ReviewerDecisionEvent.class, forThisExpense()))),
                        function("handleHumanDecision", handleHumanDecision()).then(FlowDirectiveEnum.END),
                        function("updateExpense", updateExpenseWithAnalysisResult()))
                .build();
    }

    private static FilterPredicate<ReviewerDecisionEvent> forThisExpense() {
        return (event, workflow, task) -> Objects.equals(event.expenseID(),
                expenseIDOf(task.rawInput()));
    }

    private static SerializableFunction<ReviewerDecisionEvent, ReviewerDecisionEvent> handleHumanDecision() {
        return (ReviewerDecisionEvent event) -> {
            QuarkusTransaction.requiringNew().run(
                    () -> findExpense(event.expenseID()).addReviewerDecision(event.expenseDecision()));
            return event;
        };
    }

    private static SerializableFunction<AnalysisResult, AnalysisResult> handleLlmDecision() {
        return (AnalysisResult result) -> {
            Log.infov("Final decision is: {0}", result.decision());
            applyAiDecision(result);
            return result;
        };
    }

    private SerializableFunction<AnalysisRequestedEvent, AnalysisResult> analyzeByAgents() {
        return (AnalysisRequestedEvent e) -> {
            // Send the image inline: Gemini cannot reach a localhost (LocalStack) URL
            AmazonS3Service.StoredObject receipt = amazonS3Service.download(e.attachmentLocation());
            ImageContent receiptImage = ImageContent.from(
                    Base64.getEncoder().encodeToString(receipt.content()),
                    receipt.contentType(),
                    ImageContent.DetailLevel.HIGH);

            // task
            ExpenseDecision decision = planner.analyze(receiptImage, e)
                    .toExpenseDecision(Instant.now());

            return new AnalysisResult(e.expenseID(), decision);
        };
    }

    private static SerializableFunction<AnalysisResult, AnalysisResult> updateExpenseWithAnalysisResult() {
        return (AnalysisResult result) -> {
            applyAiDecision(result);
            return result;
        };
    }

    private static void applyAiDecision(AnalysisResult result) {
        QuarkusTransaction.requiringNew().run(
                () -> findExpense(result.expenseID()).addDecision(result.decision()));
    }

    // Must run inside a transaction: the changes to the returned expense are saved on commit
    private static Expense findExpense(Long expenseID) {
        return Expense.<Expense> findByIdOptional(expenseID)
                .orElseThrow(() -> new WorkflowException(expenseIDError(expenseID)));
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
                "Expense #" + expenseID + " not found — cannot record its decision. "
                        + "It may have been deleted while the workflow was running.",
                404).build();
    }

    private record AnalysisResult(Long expenseID, ExpenseDecision decision) {
    }
}
