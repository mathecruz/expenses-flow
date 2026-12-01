package guru.quarkus.expense.infra.ai.analysis;

import java.math.BigDecimal;

public record ReceiptItem(
        String description,
        BigDecimal amount) {
}
