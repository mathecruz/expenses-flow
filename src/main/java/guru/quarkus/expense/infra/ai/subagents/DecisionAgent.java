package guru.quarkus.expense.infra.ai.subagents;

import dev.langchain4j.agentic.Agent;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.V;
import guru.quarkus.expense.infra.ai.analysis.AgentDecision;
import guru.quarkus.expense.infra.ai.analysis.BudgetAnalysis;
import guru.quarkus.expense.infra.ai.analysis.FraudAnalysis;
import guru.quarkus.expense.infra.ai.analysis.PolicyAnalysis;
import guru.quarkus.expense.infra.ai.analysis.ReceiptAnalysis;
import guru.quarkus.expense.orchestration.events.AnalysisRequestedEvent;

public interface DecisionAgent {

    @UserMessage("""
            You are responsible for making the final recommendation
            for an employee expense.

            Expense:
            {{expense}}

            Receipt analysis:
            {{receiptAnalysis}}

            Policy analysis:
            {{policyAnalysis}}

            Fraud analysis:
            {{fraudAnalysis}}

            Budget analysis:
            {{budgetAnalysis}}

            Use the following decision rules:

            APPROVE:
            The available evidence indicates that the expense complies
            with applicable policies and there are no unresolved concerns.

            REJECT:
            There is clear evidence of a policy violation.

            REVIEW:
            Information is missing, ambiguous, contradictory, or there
            is a significant concern that requires human judgment.

            Never invent information.

            If you choose REVIEW, explain exactly what the human needs
            to resolve.

            Return only the structured decision.
            """)
    @Agent(value = "Makes the final reimbursement recommendation", outputKey = "decision")
    AgentDecision decide(
            @V("receiptAnalysis") ReceiptAnalysis receiptAnalysis,
            @V("policyAnalysis") PolicyAnalysis policyAnalysis,
            @V("fraudAnalysis") FraudAnalysis fraudAnalysis,
            @V("budgetAnalysis") BudgetAnalysis budgetAnalysis,
            @V("expense") AnalysisRequestedEvent expense);
}
