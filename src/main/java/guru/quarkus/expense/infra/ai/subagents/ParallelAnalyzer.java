package guru.quarkus.expense.infra.ai.subagents;

import jakarta.enterprise.context.ApplicationScoped;

import dev.langchain4j.agentic.declarative.Output;
import dev.langchain4j.agentic.declarative.ParallelAgent;
import dev.langchain4j.service.V;
import guru.quarkus.expense.infra.ai.analysis.BudgetAnalysis;
import guru.quarkus.expense.infra.ai.analysis.FinalAnalysis;
import guru.quarkus.expense.infra.ai.analysis.FraudAnalysis;
import guru.quarkus.expense.infra.ai.analysis.PolicyAnalysis;
import guru.quarkus.expense.infra.ai.analysis.ReceiptAnalysis;
import guru.quarkus.expense.infra.ai.parallel.BudgetAgent;
import guru.quarkus.expense.infra.ai.parallel.FraudAgent;
import guru.quarkus.expense.infra.ai.parallel.PolicyAgent;
import guru.quarkus.expense.orchestration.events.AnalysisRequestedEvent;

@ApplicationScoped
public interface ParallelAnalyzer {

    @ParallelAgent(subAgents = {
            PolicyAgent.class, FraudAgent.class, BudgetAgent.class
    }, outputKey = "finalAnalysis")
    FinalAnalysis analyze(@V("receiptAnalysis") ReceiptAnalysis receiptAnalysis, @V("expense") AnalysisRequestedEvent expense);

    @Output
    static FinalAnalysis join(
            @V("policyAnalysis") PolicyAnalysis policyAnalysis,
            @V("fraudAnalysis") FraudAnalysis fraudAnalysis,
            @V("budgetAnalysis") BudgetAnalysis budgetAnalysis) {
        return new FinalAnalysis(
                policyAnalysis, fraudAnalysis, budgetAnalysis);
    }

}
