package guru.quarkus.expense.infra.ai.tools;

import java.math.BigDecimal;

record BudgetContext(BigDecimal totalBudget, BigDecimal spent) {
}
