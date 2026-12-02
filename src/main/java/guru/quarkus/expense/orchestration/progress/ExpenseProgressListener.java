package guru.quarkus.expense.orchestration.progress;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import jakarta.enterprise.context.ApplicationScoped;

import guru.quarkus.expense.orchestration.events.AnalysisRequestedEvent;
import guru.quarkus.expense.orchestration.events.ReviewerDecisionEvent;
import io.serverlessworkflow.api.types.ListenTask;
import io.serverlessworkflow.impl.WorkflowModel;
import io.serverlessworkflow.impl.lifecycle.TaskCompletedEvent;
import io.serverlessworkflow.impl.lifecycle.TaskEvent;
import io.serverlessworkflow.impl.lifecycle.TaskFailedEvent;
import io.serverlessworkflow.impl.lifecycle.TaskStartedEvent;
import io.serverlessworkflow.impl.lifecycle.WorkflowCancelledEvent;
import io.serverlessworkflow.impl.lifecycle.WorkflowCompletedEvent;
import io.serverlessworkflow.impl.lifecycle.WorkflowEvent;
import io.serverlessworkflow.impl.lifecycle.WorkflowExecutionListener;
import io.serverlessworkflow.impl.lifecycle.WorkflowFailedEvent;

/** Picked up by Quarkus Flow as a CDI bean; reports the task changes of the analyzeExpense workflow. */
@ApplicationScoped
public class ExpenseProgressListener implements WorkflowExecutionListener {

    static final String WORKFLOW_NAME = "analyzeExpense";

    private final ExpenseProgressTracker tracker;

    // The expense is only readable from the input of some tasks, so it is remembered per instance
    private final Map<String, Correlation> correlationByInstance = new ConcurrentHashMap<>();

    public ExpenseProgressListener(ExpenseProgressTracker tracker) {
        this.tracker = tracker;
    }

    @Override
    public void onTaskStarted(TaskStartedEvent event) {
        record(event, event.taskContext().task() instanceof ListenTask ? TaskState.WAITING : TaskState.RUNNING);
    }

    @Override
    public void onTaskCompleted(TaskCompletedEvent event) {
        record(event, TaskState.COMPLETED);
    }

    @Override
    public void onTaskFailed(TaskFailedEvent event) {
        record(event, TaskState.FAILED);
    }

    @Override
    public void onWorkflowCompleted(WorkflowCompletedEvent event) {
        forget(event);
    }

    @Override
    public void onWorkflowFailed(WorkflowFailedEvent event) {
        forget(event);
    }

    @Override
    public void onWorkflowCancelled(WorkflowCancelledEvent event) {
        forget(event);
    }

    private void record(TaskEvent event, TaskState state) {
        if (!isAnalyzeExpense(event)) {
            return;
        }
        String instanceID = event.workflowContext().instanceData().id();
        Correlation correlation = correlationByInstance.get(instanceID);
        if (correlation == null) {
            correlation = correlationOf(event.taskContext().rawInput());
            if (correlation == null) {
                return;
            }
            correlationByInstance.put(instanceID, correlation);
        }
        tracker.record(new TaskProgress(correlation.expenseID(), correlation.attachmentLocation(),
                event.taskContext().taskName(), state));
    }

    private void forget(WorkflowEvent event) {
        correlationByInstance.remove(event.workflowContext().instanceData().id());
    }

    private static boolean isAnalyzeExpense(WorkflowEvent event) {
        return WORKFLOW_NAME.equals(event.workflowContext().definition().id().name());
    }

    // Task inputs are Java objects while running, or maps once the instance is restored from the database
    static Correlation correlationOf(WorkflowModel input) {
        if (input == null) {
            return null;
        }
        Object value = input.asJavaObject();
        if (value instanceof AnalysisRequestedEvent requested) {
            return new Correlation(requested.expenseID(), requested.attachmentLocation());
        }
        if (value instanceof ReviewerDecisionEvent decision) {
            return new Correlation(decision.expenseID(), null);
        }
        return input.asMap()
                .filter(fields -> fields.get("expenseID") instanceof Number)
                .map(fields -> new Correlation(((Number) fields.get("expenseID")).longValue(),
                        fields.get("attachmentLocation") instanceof String location ? location : null))
                .orElse(null);
    }

    record Correlation(Long expenseID, String attachmentLocation) {
    }
}
