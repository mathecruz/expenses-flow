package guru.quarkus.expense.infra.ai.analysis;

public record FinalAnalysis(
        PolicyAnalysis policyAnalysis, FraudAnalysis fraudAnalysis, BudgetAnalysis budgetAnalysis) {
}
