package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.client.MaterialCatalog;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.AddBudgetComponentRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.BudgetComponentResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class BudgetComponentServiceImpl implements BudgetComponentService {

    private static final String CATALOG_UNAVAILABLE = "Katalog bahan baku tidak tersedia";

    private final BudgetRepository budgets;
    private final BudgetComponentRepository components;
    private final SequenceIdGenerator ids;
    private final Optional<MaterialCatalog> catalog;
    private final Optional<ComponentUsagePolicy> usage;
    private final Clock clock;
    private final TransactionTemplate writes;

    public BudgetComponentServiceImpl(BudgetRepository budgets, BudgetComponentRepository components,
                                  SequenceIdGenerator ids, Optional<MaterialCatalog> catalog,
                                  Optional<ComponentUsagePolicy> usage, Clock clock,
                                  PlatformTransactionManager transactionManager) {
        this.budgets = budgets;
        this.components = components;
        this.ids = ids;
        this.catalog = catalog;
        this.usage = usage;
        this.clock = clock;
        this.writes = new TransactionTemplate(transactionManager);
        this.writes.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
    }

    @Override
    public List<BudgetComponentResponseDTO> getBudgetComponentsByBudgetId(String budgetId) {
        requireBudget(budgetId);
        return components.findByBudget_IdOrderById(budgetId).stream()
                .map(component -> convertToBudgetComponentResponseDTO(budgetId, component)).toList();
    }

    @Override
    public BudgetComponentResponseDTO getBudgetComponentById(String budgetId, String id) {
        return convertToBudgetComponentResponseDTO(budgetId, findComponent(budgetId, id));
    }

    @Override
    public BudgetComponentResponseDTO addBudgetComponent(String budgetId, AddBudgetComponentRequestDTO request) {
        requireBudget(budgetId);
        ValidatedComponent validated = validate(request);
        return writes.execute(status -> {
            Budget budget = lockBudget(budgetId);
            validateBudgetAllocation(budget, 0L, validated.allocation());
            OffsetDateTime now = now();
            var component = new BudgetComponent(ids.next("BGC", "budget_component_id_seq"), budget, now);
            return save(budgetId, component, request, validated, now);
        });
    }

    @Override
    public BudgetComponentResponseDTO updateBudgetComponent(String budgetId, String id,
            AddBudgetComponentRequestDTO request) {
        if (!components.existsByIdAndBudget_Id(id, budgetId)) {
            throw componentNotFound();
        }
        ValidatedComponent validated = validate(request);
        return writes.execute(status -> {
            Budget budget = lockBudget(budgetId);
            BudgetComponent component = findComponent(budgetId, id);
            validateBudgetAllocation(budget, component.getAllocatedAmount(), validated.allocation());
            usage.ifPresent(policy -> policy.validateUpdate(id, validated.allocation(), validated.maxRate()));
            return save(budgetId, component, request, validated, now());
        });
    }

    private ValidatedComponent validate(AddBudgetComponentRequestDTO request) {
        long allocation = exactRupiah(request.allocatedAmount(), 1, "Alokasi");
        long maxRate = exactRupiah(request.maxRate(), 0, "Tarif maksimum");
        // Resolve external data before taking any financial row lock.
        MaterialCatalog provider = catalog.orElseThrow(() -> new ServiceUnavailableException(CATALOG_UNAVAILABLE));
        MaterialCatalog.Material material = provider.findById(request.materialId())
                .orElseThrow(() -> new NotFoundException("Bahan baku tidak ditemukan"));
        if (!material.active()) {
            throw new BadRequestException("Bahan baku tidak aktif");
        }
        if (material.name() == null || material.name().isBlank() || material.name().length() > 255) {
            throw new ServiceUnavailableException(CATALOG_UNAVAILABLE);
        }
        return new ValidatedComponent(allocation, maxRate, material.name());
    }

    private static long exactRupiah(BigDecimal value, long minimum, String label) {
        final long amount;
        try {
            amount = value.longValueExact();
        } catch (ArithmeticException ex) {
            throw new BadRequestException(label + " harus berupa Rupiah bulat dalam rentang yang didukung");
        }
        if (amount < minimum) {
            throw new BadRequestException(label + " harus minimal " + minimum);
        }
        return amount;
    }

    private void validateBudgetAllocation(Budget budget, long previous, long proposed) {
        long otherAllocations = Math.subtractExact(components.totalAllocated(budget.getId()), previous);
        // Equivalent to other + proposed <= total, without overflowing the sum.
        if (proposed > Math.subtractExact(budget.getTotalBudget(), otherAllocations)) {
            throw new BadRequestException("Total alokasi komponen melebihi total anggaran");
        }
    }

    private BudgetComponentResponseDTO save(String budgetId, BudgetComponent component,
            AddBudgetComponentRequestDTO request,
                                         ValidatedComponent validated, OffsetDateTime now) {
        component.update(request.materialId(), validated.name(), validated.allocation(), validated.maxRate(),
                request.rateBasis(), request.description(), now);
        return convertToBudgetComponentResponseDTO(budgetId, components.saveAndFlush(component));
    }

    private void requireBudget(String budgetId) {
        if (!budgets.existsById(budgetId)) {
            throw new NotFoundException("Anggaran tidak ditemukan");
        }
    }

    private Budget lockBudget(String id) {
        return budgets.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Anggaran tidak ditemukan"));
    }

    private BudgetComponent findComponent(String budgetId, String id) {
        return components.findByIdAndBudget_Id(id, budgetId).orElseThrow(BudgetComponentServiceImpl::componentNotFound);
    }

    private static NotFoundException componentNotFound() {
        return new NotFoundException("Komponen anggaran tidak ditemukan");
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock.withZone(TimeConfig.ZONE)).truncatedTo(ChronoUnit.MICROS);
    }

    private static BudgetComponentResponseDTO convertToBudgetComponentResponseDTO(String budgetId,
            BudgetComponent component) {
        return new BudgetComponentResponseDTO(component.getId(), budgetId, component.getMaterialId(),
                component.getComponentName(), component.getAllocatedAmount(), component.getMaxRate(),
                component.getRateBasis(), component.getDescription(), jakartaTime(component.getCreatedAt()),
                jakartaTime(component.getUpdatedAt()));
    }

    private static OffsetDateTime jakartaTime(OffsetDateTime time) {
        return time.atZoneSameInstant(TimeConfig.ZONE).toOffsetDateTime();
    }

    private record ValidatedComponent(long allocation, long maxRate, String name) {
    }
}
