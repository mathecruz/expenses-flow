package guru.quarkus.expense.presentation.data;

import guru.quarkus.expense.domain.expense.Decision;

public record HumanDecisionRequest(Decision decision, String explanation) {
}
