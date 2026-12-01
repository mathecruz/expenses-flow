package guru.quarkus.expense.infra;

import java.math.BigDecimal;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.transaction.Transactional;

import guru.quarkus.expense.domain.budget.Budget;
import io.quarkus.runtime.StartupEvent;

/* import.sql only runs when Hibernate creates the schema; with "update" the budget is seeded here. */
@ApplicationScoped
public class BudgetSeeder {

    @Transactional
    void seed(@Observes StartupEvent event) {
        if (Budget.count() == 0) {
            Budget budget = new Budget();
            budget.totalBudget = new BigDecimal("20000.00");
            budget.spent = new BigDecimal("19000.00");
            budget.persist();
        }
    }
}
