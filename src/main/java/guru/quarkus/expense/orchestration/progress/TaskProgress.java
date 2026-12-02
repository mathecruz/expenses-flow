package guru.quarkus.expense.orchestration.progress;

/**
 * A task of an expense's analysis workflow changed state. {@code attachmentLocation} is null when the
 * workflow instance was restored after a restart.
 */
public record TaskProgress(Long expenseID, String attachmentLocation, String task, TaskState state) {
}
