package id.ac.ui.cs.apap.simbg5.repository;

import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BudgetComponentRepository extends JpaRepository<BudgetComponent, String> {

    List<BudgetComponent> findByBudget_IdOrderById(String budgetId);

    Optional<BudgetComponent> findByIdAndBudget_Id(String id, String budgetId);

    boolean existsByIdAndBudget_Id(String id, String budgetId);

    @Query("select coalesce(sum(c.allocatedAmount), 0) from BudgetComponent c where c.budget.id = :budgetId")
    long totalAllocated(@Param("budgetId") String budgetId);

    @Query("""
            select c.budget.id as budgetId, sum(c.allocatedAmount) as allocatedAmount
            from BudgetComponent c where c.budget.id in :budgetIds group by c.budget.id
            """)
    List<AllocationTotal> totalAllocatedForBudgets(@Param("budgetIds") Collection<String> budgetIds);

    interface AllocationTotal {

        String getBudgetId();

        long getAllocatedAmount();
    }
}
