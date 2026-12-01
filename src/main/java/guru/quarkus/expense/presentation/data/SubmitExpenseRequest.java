package guru.quarkus.expense.presentation.data;

import java.math.BigDecimal;

public record SubmitExpenseRequest(String attachmentLocation, BigDecimal amount, String description) {
}
