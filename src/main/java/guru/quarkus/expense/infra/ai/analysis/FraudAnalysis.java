package guru.quarkus.expense.infra.ai.analysis;

import java.util.List;

public record FraudAnalysis(
        RiskLevel riskLevel,
        double confidence,
        List<String> findings,
        boolean requiresHumanReview) {
}
