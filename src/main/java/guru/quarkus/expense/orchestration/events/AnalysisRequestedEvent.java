package guru.quarkus.expense.orchestration.events;

public record AnalysisRequestedEvent(
        String attachmentLocation,
        Long expenseID,
        String description,
        // Double, not BigDecimal: quarkus-flow-langchain4j 1.4.0 maps BigDecimal to "object" in the
        // agent input schema and then rejects the numeric value
        Double amount) {

    public static final String CE_TYPE = "guru.quarkus.expense.analysis.requested";
}
