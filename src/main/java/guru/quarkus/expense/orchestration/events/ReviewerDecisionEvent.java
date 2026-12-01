package guru.quarkus.expense.orchestration.events;

import guru.quarkus.expense.domain.expense.ExpenseDecision;

public record ReviewerDecisionEvent(Long expenseID, ExpenseDecision expenseDecision) {
    public static final String CE_TYPE = "guru.quarkus.expense.reviewer.decision";
}
