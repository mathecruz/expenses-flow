package guru.quarkus.expense.orchestration;

import static io.quarkiverse.flow.dsl.FlowDSL.emitJson;
import static io.quarkiverse.flow.dsl.FlowDSL.function;

import jakarta.enterprise.context.ApplicationScoped;

import guru.quarkus.expense.domain.expense.Expense;
import guru.quarkus.expense.domain.expense.Receipt;
import guru.quarkus.expense.orchestration.events.AnalysisRequestedEvent;
import guru.quarkus.expense.presentation.data.SubmitExpenseRequest;
import io.quarkiverse.flow.Flow;
import io.quarkiverse.flow.dsl.FlowWorkflowBuilder;
import io.quarkiverse.flow.dsl.types.SerializableFunction;
import io.quarkus.narayana.jta.QuarkusTransaction;
import io.serverlessworkflow.api.types.Workflow;

@ApplicationScoped
public class ProcessExpenseFlow extends Flow {

    @Override
    public Workflow descriptor() {
        return FlowWorkflowBuilder
                .workflow("processReceiptFlow", "expenseFlow", "0.1.0")
                .tasks(
                        function("persist", persist()),
                        emitJson(AnalysisRequestedEvent.CE_TYPE, AnalysisRequestedEvent.class))
                .build();
    }

    private static SerializableFunction<SubmitExpenseRequest, AnalysisRequestedEvent> persist() {
        return (SubmitExpenseRequest in) -> {
            // committed before the event is emitted, because the analysis flow reads the expense back
            Expense expense = QuarkusTransaction.requiringNew().call(() -> {
                Receipt receipt = new Receipt(in.attachmentLocation());
                receipt.persist();

                Expense created = new Expense(receipt, in.amount(), in.description());
                created.persist();
                return created;
            });
            return new AnalysisRequestedEvent(
                    in.attachmentLocation(), expense.id, in.description(), in.amount().doubleValue());
        };
    }
}
