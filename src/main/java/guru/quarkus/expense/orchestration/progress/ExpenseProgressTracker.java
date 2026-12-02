package guru.quarkus.expense.orchestration.progress;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.enterprise.context.ApplicationScoped;

import guru.quarkus.expense.domain.expense.Expense;
import io.smallrye.mutiny.Multi;
import io.smallrye.mutiny.operators.multi.processors.BroadcastProcessor;
import io.smallrye.mutiny.operators.multi.processors.SerializedProcessor;

/**
 * Keeps the task states of the {@code analyzeExpense} workflow per expense and broadcasts every change, so the
 * frontend can draw the workflow while it runs.
 */
@ApplicationScoped
public class ExpenseProgressTracker {

    // Task names of AnalyzeExpenseFlow
    static final String ANALYZE_BY_AGENTS = "analyzeByAgents";
    static final String HANDLE_LLM_DECISION = "handleLlmDecision";
    static final String ROUTE = "route";
    static final String CALL_REVIEWER = "callReviewer";
    static final String WAIT_HUMAN = "waitHuman";
    static final String HANDLE_HUMAN_DECISION = "handleHumanDecision";
    static final String UPDATE_EXPENSE = "updateExpense";

    private static final List<String> UNTIL_REVIEW = List.of(ANALYZE_BY_AGENTS, HANDLE_LLM_DECISION, ROUTE,
            CALL_REVIEWER);

    // In memory only: after a restart, the progress of an expense is derived from its status instead
    private final Map<Long, Map<String, TaskState>> tasksByExpense = new ConcurrentHashMap<>();

    // Workflow tasks run on several threads, and a broadcast processor must not be fed concurrently
    private final SerializedProcessor<TaskProgress, TaskProgress> updates = BroadcastProcessor.<TaskProgress> create()
            .serialized();

    void record(TaskProgress progress) {
        tasksByExpense.computeIfAbsent(progress.expenseID(), id -> new ConcurrentHashMap<>())
                .put(progress.task(), progress.state());
        updates.onNext(progress);
    }

    public Multi<TaskProgress> updates() {
        // Without a buffer, a subscriber that has not requested items yet would fail on the next broadcast
        return Multi.createFrom().publisher(updates).onOverflow().buffer(256);
    }

    public ExpenseProgress snapshot(Expense expense) {
        // A restored instance only reports the tasks it runs after the restart, so the earlier ones come from the expense
        Map<String, TaskState> tasks = derivedFrom(expense);
        tasks.putAll(tasksByExpense.getOrDefault(expense.id, Map.of()));
        return new ExpenseProgress(expense.id, Map.copyOf(tasks));
    }

    static Map<String, TaskState> derivedFrom(Expense expense) {
        Map<String, TaskState> tasks = new HashMap<>();
        switch (expense.status) {
            // The analysis may be running or may have died with the app: nothing is known
            case SUBMITTED -> {
            }
            case REQUIRES_HUMAN_REVIEW -> {
                UNTIL_REVIEW.forEach(task -> tasks.put(task, TaskState.COMPLETED));
                tasks.put(WAIT_HUMAN, TaskState.WAITING);
            }
            case AI_REVIEWED, APPROVED, REJECTED -> {
                if (decidedByReviewer(expense)) {
                    UNTIL_REVIEW.forEach(task -> tasks.put(task, TaskState.COMPLETED));
                    tasks.put(WAIT_HUMAN, TaskState.COMPLETED);
                    tasks.put(HANDLE_HUMAN_DECISION, TaskState.COMPLETED);
                } else {
                    List.of(ANALYZE_BY_AGENTS, HANDLE_LLM_DECISION, ROUTE, UPDATE_EXPENSE)
                            .forEach(task -> tasks.put(task, TaskState.COMPLETED));
                }
            }
        }
        return tasks;
    }

    // The AI's decision is always the first one, so a second one comes from the reviewer
    private static boolean decidedByReviewer(Expense expense) {
        return expense.decisions != null && expense.decisions.size() > 1;
    }
}
