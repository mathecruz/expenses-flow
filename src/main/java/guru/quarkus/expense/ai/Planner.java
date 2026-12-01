package guru.quarkus.expense.ai;

import dev.langchain4j.agentic.declarative.SequenceAgent;
import dev.langchain4j.data.message.ImageContent;
import dev.langchain4j.service.V;
import guru.quarkus.expense.ai.subagents.DecisionAgent;
import guru.quarkus.expense.ai.subagents.ParallelAnalyzer;
import guru.quarkus.expense.ai.subagents.ReceiptAgent;
import guru.quarkus.expense.domain.AnalysisRequestedEvent;
import guru.quarkus.expense.domain.AgentDecision;

public interface Planner {

    @SequenceAgent(subAgents = {ReceiptAgent.class, ParallelAnalyzer.class, DecisionAgent.class}, outputKey = "decision")
    AgentDecision analyze(@V("receiptImage") ImageContent receiptImage, @V("expense") AnalysisRequestedEvent event);
}
