package guru.quarkus.expense.infra.ai.analysis;

import java.util.List;

public record PolicyAnalysis(
        boolean compliant,
        List<String> violations,
        List<String> missingInformation,
        String explanation) {
}
