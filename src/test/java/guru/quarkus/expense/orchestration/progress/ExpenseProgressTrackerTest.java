package guru.quarkus.expense.orchestration.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import guru.quarkus.expense.domain.expense.Decision;
import guru.quarkus.expense.domain.expense.Expense;
import guru.quarkus.expense.domain.expense.ExpenseDecision;
import guru.quarkus.expense.domain.expense.Receipt;

class ExpenseProgressTrackerTest {

    @Test
    void nothingIsKnownWhileTheExpenseIsSubmitted() {
        assertTrue(ExpenseProgressTracker.derivedFrom(expense()).isEmpty());
    }

    @Test
    void anExpenseRequiringReviewWaitsForTheReviewer() {
        Expense expense = expense();
        expense.addDecision(ExpenseDecision.byReviewer(Decision.REVIEW, "AI is unsure"));

        Map<String, TaskState> tasks = ExpenseProgressTracker.derivedFrom(expense);

        assertEquals(TaskState.COMPLETED, tasks.get("callReviewer"));
        assertEquals(TaskState.WAITING, tasks.get("waitHuman"));
        assertNull(tasks.get("handleHumanDecision"));
        assertNull(tasks.get("updateExpense"));
    }

    @Test
    void anExpenseDecidedByTheReviewerWentThroughTheReviewPath() {
        Expense expense = expense();
        expense.addDecision(ExpenseDecision.byReviewer(Decision.REVIEW, "AI is unsure"));
        expense.addReviewerDecision(ExpenseDecision.byReviewer(Decision.APPROVE, "Looks fine"));

        Map<String, TaskState> tasks = ExpenseProgressTracker.derivedFrom(expense);

        assertEquals(TaskState.COMPLETED, tasks.get("waitHuman"));
        assertEquals(TaskState.COMPLETED, tasks.get("handleHumanDecision"));
        assertNull(tasks.get("updateExpense"));
    }

    @Test
    void anExpenseDecidedByTheAiWentStraightToUpdate() {
        Expense expense = expense();
        expense.addDecision(ExpenseDecision.byReviewer(Decision.REJECT, "Duplicate receipt"));

        Map<String, TaskState> tasks = ExpenseProgressTracker.derivedFrom(expense);

        assertEquals(TaskState.COMPLETED, tasks.get("updateExpense"));
        assertNull(tasks.get("callReviewer"));
    }

    @Test
    void recordedProgressWinsOverTheDerivedOne() {
        ExpenseProgressTracker tracker = new ExpenseProgressTracker();
        Expense expense = expense();
        expense.id = 42L;
        List<TaskProgress> received = new ArrayList<>();
        tracker.updates().subscribe().with(received::add);

        tracker.record(new TaskProgress(42L, "receipt", "analyzeByAgents", TaskState.RUNNING));

        assertEquals(Map.of("analyzeByAgents", TaskState.RUNNING), tracker.snapshot(expense).tasks());
        assertEquals(1, received.size());
    }

    @Test
    void aRestoredInstanceKeepsTheTasksItRanBeforeTheRestart() {
        ExpenseProgressTracker tracker = new ExpenseProgressTracker();
        Expense expense = expense();
        expense.id = 7L;
        expense.addDecision(ExpenseDecision.byReviewer(Decision.REVIEW, "AI is unsure"));

        tracker.record(new TaskProgress(7L, null, "waitHuman", TaskState.WAITING));

        Map<String, TaskState> tasks = tracker.snapshot(expense).tasks();
        assertEquals(TaskState.COMPLETED, tasks.get("analyzeByAgents"));
        assertEquals(TaskState.WAITING, tasks.get("waitHuman"));
    }

    private static Expense expense() {
        return new Expense(new Receipt("receipt"), BigDecimal.TEN, "Team lunch");
    }
}
