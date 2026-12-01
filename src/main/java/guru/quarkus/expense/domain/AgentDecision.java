package guru.quarkus.expense.domain;

import java.time.Instant;
import java.util.List;

/* What the DecisionAgent returns. It has no timestamp, so the model cannot invent one; see toExpenseDecision. */
public record AgentDecision(
        Decision decision,
        String explanation,
        List<String> reasons,
        List<String> requiredHumanActions
) {

    public ExpenseDecision toExpenseDecision(Instant decidedAt) {
        return new ExpenseDecision(decision, explanation, reasons, requiredHumanActions, decidedAt);
    }
}
