package guru.quarkus.expense.orchestration.progress;

import java.util.Map;

/** The state of each task of an expense's analysis workflow reached so far, keyed by task name. */
public record ExpenseProgress(Long expenseID, Map<String, TaskState> tasks) {
}
