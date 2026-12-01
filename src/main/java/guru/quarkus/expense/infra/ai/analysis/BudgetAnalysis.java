package guru.quarkus.expense.infra.ai.analysis;

import java.math.BigDecimal;

public record BudgetAnalysis(
        BigDecimal budget,
        BigDecimal spent,
        BigDecimal expenseAmount,
        BigDecimal remainingBudget,
        boolean budgetConcern,
        String explanation) {
}
