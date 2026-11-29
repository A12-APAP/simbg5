package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.request.budget.AddBudgetRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budgetcomponent.BudgetComponentResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.budget.BudgetRealizationResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.repository.ledger.InvoicePaymentRepository;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BudgetServiceImpl implements BudgetService {

    private static final Sort NEWEST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final BudgetRepository budgets;
    private final BudgetComponentRepository components;
    private final SequenceIdGenerator ids;
    private final Mbg2Client mbg2;
    private final Clock clock;
    private final SchoolScope schoolScope;
    private final InvoicePaymentRepository payments;

    public BudgetServiceImpl(BudgetRepository budgets, BudgetComponentRepository components,
                             SequenceIdGenerator ids, Mbg2Client mbg2, Clock clock,
                             SchoolScope schoolScope,
                             InvoicePaymentRepository payments) {
        this.budgets = budgets;
        this.components = components;
        this.ids = ids;
        this.mbg2 = mbg2;
        this.clock = clock;
        this.schoolScope = schoolScope;
        this.payments = payments;
    }

    @Override
    public BigInteger getTotalBudgetAmount() {
        BigInteger total = BigInteger.ZERO;
        for (Budget budget : budgets.findAll()) {
            total = total.add(BigInteger.valueOf(budget.getTotalBudget()));
        }
        return total;
    }

    @Override
    public Budget lockBudget(String id) {
        return budgets.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Anggaran tidak ditemukan"));
    }

    @Override
    public void requireScope(CurrentUser user, String id) {
        if (user.hasRole(Role.KEPALA_SPPG)) {
            String schoolId = budgets.findSchoolId(id)
                    .orElseThrow(() -> new NotFoundException("Anggaran tidak ditemukan"));
            schoolScope.requireSchool(user, schoolId);
        }
    }

    @Override
    public List<BudgetResponseDTO> getAllBudget() {
        return convertToBudgetResponses(budgets.findAll(NEWEST));
    }

    @Override
    public List<BudgetResponseDTO> getClaimBudgets(CurrentUser user) {
        if (!user.hasRole(Role.KEPALA_SPPG)) {
            return getAllBudget();
        }
        Set<String> schoolIds = schoolScope.getSchoolIds(user);
        if (schoolIds.isEmpty()) {
            return List.of();
        }
        List<Budget> allBudgets = budgets.findAllBySchoolIdIn(schoolIds, NEWEST);
        return convertToBudgetResponses(allBudgets);
    }

    private List<BudgetResponseDTO> convertToBudgetResponses(List<Budget> allBudgets) {
        if (allBudgets.isEmpty()) {
            return List.of();
        }
        Map<String, String> schoolNames = mbg2.listSekolah().stream()
                .collect(Collectors.toMap(SchoolResponseDTO::id, SchoolResponseDTO::nama));
        return convertToBudgetResponses(allBudgets, schoolNames);
    }

    private List<BudgetResponseDTO> convertToBudgetResponses(List<Budget> allBudgets, Map<String, String> schoolNames) {
        if (allBudgets.isEmpty()) {
            return List.of();
        }
        List<String> budgetIds = allBudgets.stream().map(Budget::getId).toList();
        Map<String, Long> allocations = components.totalAllocatedForBudgets(budgetIds).stream()
                .collect(Collectors.toMap(BudgetComponentRepository.AllocationTotal::getBudgetId,
                        BudgetComponentRepository.AllocationTotal::getAllocatedAmount));

        List<BudgetResponseDTO> response = new ArrayList<>();
        for (Budget budget : allBudgets) {
            String schoolName = schoolNames.get(budget.getSchoolId());
            long totalAllocated = allocations.getOrDefault(budget.getId(), 0L);
            response.add(convertToBudgetResponseDTO(budget, schoolName, totalAllocated));
        }
        return List.copyOf(response);
    }

    @Override
    public BudgetResponseDTO getBudgetById(String id) {
        Budget budget = findBudget(id);
        String schoolName = mbg2.findSekolah(budget.getSchoolId()).map(SchoolResponseDTO::nama).orElse(null);
        long totalAllocated = components.totalAllocated(id);
        return convertToBudgetResponseDTO(budget, schoolName, totalAllocated);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public List<BudgetResponseDTO> getInternalBudgets(String schoolId, LocalDate from, LocalDate to) {
        return convertToBudgetResponses(findReportBudgets(schoolId, from, to), Map.of());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public BudgetRealizationResponseDTO getBudgetRealization(String schoolId, LocalDate from, LocalDate to) {
        List<Budget> selectedBudgets = findReportBudgets(schoolId, from, to);
        if (selectedBudgets.isEmpty()) {
            return new BudgetRealizationResponseDTO(BigInteger.ZERO, BigInteger.ZERO, BigInteger.ZERO,
                    BigInteger.ZERO, BigDecimal.ZERO);
        }
        List<String> budgetIds = selectedBudgets.stream().map(Budget::getId).toList();
        BigInteger totalBudget = selectedBudgets.stream().map(budget -> BigInteger.valueOf(budget.getTotalBudget()))
                .reduce(BigInteger.ZERO, BigInteger::add);
        BigInteger totalAllocated = components.totalAllocatedForBudgets(budgetIds).stream()
                .map(allocation -> BigInteger.valueOf(allocation.getAllocatedAmount()))
                .reduce(BigInteger.ZERO, BigInteger::add);
        BigInteger realized = payments.getPaidAmountForBudgets(budgetIds, from, to);
        BigInteger remaining = totalBudget.subtract(realized).max(BigInteger.ZERO);
        BigDecimal percentage = new BigDecimal(realized).movePointRight(2)
                .divide(new BigDecimal(totalBudget), 2, RoundingMode.HALF_UP);
        return new BudgetRealizationResponseDTO(totalBudget, totalAllocated, realized, remaining, percentage);
    }

    private List<Budget> findReportBudgets(String schoolId, LocalDate from, LocalDate to) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("Tanggal awal tidak boleh setelah tanggal akhir");
        }
        return budgets.findForInternalReport(schoolId, from, to, NEWEST);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public BudgetDetailResponseDTO getInternalBudgetById(String id) {
        Budget budget = findBudget(id);
        long totalAllocated = components.totalAllocated(id);
        BudgetResponseDTO response = convertToBudgetResponseDTO(budget, null, totalAllocated);
        List<BudgetComponentResponseDTO> detail = components.findByBudget_IdOrderById(id).stream()
                .map(component -> BudgetComponentServiceImpl.convertToBudgetComponentResponseDTO(id, component))
                .toList();
        return new BudgetDetailResponseDTO(response, detail);
    }

    @Override
    public BudgetResponseDTO createBudget(AddBudgetRequestDTO request) {
        long total = validate(request);
        SchoolResponseDTO school = mbg2.findSekolah(request.sekolahId())
                .orElseThrow(() -> new NotFoundException("Sekolah tidak ditemukan"));
        OffsetDateTime now = OffsetDateTime.now(clock.withZone(TimeConfig.ZONE)).truncatedTo(ChronoUnit.MICROS);
        Budget budget = new Budget(ids.next("ANG", "anggaran_id_seq"), request.sekolahId(), request.startPeriod(),
                request.endPeriod(), total, request.status(), request.description(), now);
        Budget savedBudget = budgets.saveAndFlush(budget);
        return convertToBudgetResponseDTO(savedBudget, school.nama(), 0L);
    }

    private static long validate(AddBudgetRequestDTO request) {
        if (request.endPeriod().isBefore(request.startPeriod())) {
            throw new BadRequestException("Tanggal akhir periode tidak boleh lebih awal dari tanggal awal");
        }
        final long total;
        try {
            total = request.totalAnggaran().longValueExact();
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Total anggaran harus berupa Rupiah bulat dalam rentang yang didukung");
        }
        if (total <= 0) {
            throw new BadRequestException("Total anggaran harus lebih besar dari 0");
        }
        return total;
    }

    private Budget findBudget(String id) {
        return budgets.findById(id).orElseThrow(() -> new NotFoundException("Anggaran tidak ditemukan"));
    }

    private static BudgetResponseDTO convertToBudgetResponseDTO(Budget budget, String schoolName, long totalAllocated) {
        return new BudgetResponseDTO(budget.getId(), budget.getSchoolId(), schoolName, budget.getStartPeriod(),
                budget.getEndPeriod(), budget.getTotalBudget(), budget.getStatus(), budget.getDescription(),
                inJakarta(budget.getCreatedAt()), inJakarta(budget.getUpdatedAt()), totalAllocated,
                Math.subtractExact(budget.getTotalBudget(), totalAllocated));
    }

    private static OffsetDateTime inJakarta(OffsetDateTime time) {
        return time.atZoneSameInstant(TimeConfig.ZONE).toOffsetDateTime();
    }
}
