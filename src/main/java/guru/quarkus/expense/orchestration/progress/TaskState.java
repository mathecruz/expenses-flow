package guru.quarkus.expense.orchestration.progress;

public enum TaskState {
    RUNNING,
    WAITING,
    COMPLETED,
    FAILED
}
