package guru.quarkus.expense.infra.ai.analysis;

import java.time.Instant;
import java.util.List;

import guru.quarkus.expense.domain.expense.Decision;
import guru.quarkus.expense.domain.expense.ExpenseDecision;

/* What the DecisionAgent returns. It has no timestamp, so the model cannot invent one; see toExpenseDecision. */
public record AgentDecision(
        Decision decision,
        String explanation,
        List<String> reasons,
        List<String> requiredHumanActions) {

    public ExpenseDecision toExpenseDecision(Instant decidedAt) {
        return new ExpenseDecision(decision, explanation, reasons, requiredHumanActions, decidedAt);
    }
}
