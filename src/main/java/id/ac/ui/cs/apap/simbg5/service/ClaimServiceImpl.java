package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.security.scope.SchoolScope;
import id.ac.ui.cs.apap.simbg5.client.Mbg4Client;
import id.ac.ui.cs.apap.simbg5.client.Mbg4Client.PurchaseOrder;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.AddClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.ChangeClaimStatusRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimDetailResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.ClaimStatusLogResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.request.claim.UpdateClaimRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claim.InternalClaimResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.model.BudgetStatus;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.repository.ledger.ClaimStatusLog;
import id.ac.ui.cs.apap.simbg5.repository.ClaimRepository;
import id.ac.ui.cs.apap.simbg5.repository.ledger.ClaimStatusLogRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimServiceImpl implements ClaimService {
    private final ClaimRepository claims;
    private final ClaimItemRepository items;
    private final ClaimStatusLogRepository history;
    private final BudgetService budgets;
    private final SequenceIdGenerator ids;
    private final BudgetComponentService components;
    private final SchoolScope schoolScope;
    private final Clock clock;
    private final Mbg4Client mbg4;

    public ClaimServiceImpl(ClaimRepository claims, ClaimItemRepository items, ClaimStatusLogRepository history,
                        BudgetService budgets, SequenceIdGenerator ids, BudgetComponentService components,
                        Clock clock, SchoolScope schoolScope, Mbg4Client mbg4) {
        this.claims = claims;
        this.items = items;
        this.history = history;
        this.budgets = budgets;
        this.ids = ids;
        this.components = components;
        this.clock = clock;
        this.mbg4 = mbg4;
        this.schoolScope = schoolScope;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public List<ClaimResponseDTO> getAllClaims(CurrentUser user) {
        boolean kepala = user.hasRole(Role.KEPALA_SPPG);
        Set<String> schoolIds = kepala ? schoolScope.getSchoolIds(user) : Set.of();
        var rows = kepala
                ? (schoolIds.isEmpty() ? List.<Claim>of() : claims.findScopedClaims(user.id(), schoolIds))
                : claims.findAllByOrderByCreatedAtDescIdDesc();
        return rows.stream().map(c -> new ClaimResponseDTO(c.getId(), c.getBudgetId(), c.getClaimDate(),
                c.getTotalAmount(), c.getStatus())).toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public ClaimDetailResponseDTO getClaimById(CurrentUser user, String id) {
        return toResponse(findClaim(user, id));
    }
    @Override
    public ClaimDetailResponseDTO getClaimForInvoice(CurrentUser user, String id) {
        return toResponse(findOwnedClaim(user, id));
    }

    @Transactional(readOnly = true)
    @Override
    public InternalClaimResponseDTO getInternalClaimById(String id) {
        Claim claim = claims.findById(id).orElseThrow(() -> new NotFoundException("Klaim tidak ditemukan"));
        return new InternalClaimResponseDTO(claim.getId(), claim.getBudgetId(), claim.getClaimDate(),
                claim.getStatus(), claim.getTotalAmount(), claim.getApprovedAt());
    }
    @Override
    public List<PurchaseOrder> getProcurementOrders(CurrentUser user, String claimId, LocalDate from, LocalDate to) {
        String dapurId = getKitchen(user, claimId);
        if (from != null && to != null && from.isAfter(to)) {
            throw new BadRequestException("Tanggal awal tidak boleh setelah tanggal akhir");
        }
        List<PurchaseOrder> orders = mbg4.listEligibleOrders(dapurId, from, to);
        if (dapurId == null) {
            return orders;
        }
        return orders.stream().filter(order -> dapurId.equals(order.dapurId())).toList();
    }
    @Override
    public PurchaseOrder getProcurementOrder(CurrentUser user, String claimId, String orderId) {
        String dapurId = getKitchen(user, claimId);
        PurchaseOrder order = mbg4.requireEligibleOrder(orderId);
        if (dapurId != null && !dapurId.equals(order.dapurId())) {
            throw new NotFoundException("Pesanan pengadaan yang dapat diklaim tidak ditemukan");
        }
        return order;
    }

    private String getKitchen(CurrentUser user, String claimId) {
        findClaim(user, claimId);
        return user.hasRole(Role.KEPALA_SPPG) ? user.dapurId() : null;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public ClaimDetailResponseDTO createClaim(CurrentUser user, AddClaimRequestDTO request) {
        budgets.requireScope(user, request.anggaranId());
        Budget budget = budgets.lockBudget(request.anggaranId());
        validateBudget(budget, request.claimDate());
        OffsetDateTime timestamp = now();
        Claim claim = new Claim(ids.next("CLM", "claim_id_seq"), budget.getId(),
                request.claimDate(), request.description(), user.id(), timestamp);
        Claim savedClaim = claims.saveAndFlush(claim);
        logStatus(savedClaim, user.id(), null, timestamp);
        return toResponse(savedClaim);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public ClaimDetailResponseDTO updateClaim(CurrentUser user, String id, UpdateClaimRequestDTO request) {
        Budget budget = lockClaimBudget(user, id);
        Claim claim = findOwnedClaim(user, id);
        requireDraft(claim);
        validateBudget(budget, request.claimDate());
        claim.edit(request.claimDate(), request.description(), now());
        return toResponse(claim);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public ClaimDetailResponseDTO changeStatus(CurrentUser user, String id, ChangeClaimStatusRequestDTO request) {
        lockClaimBudget(user, id);
        Claim claim = findOwnedClaim(user, id);
        ClaimStatus next = request.status();
        if ((next == ClaimStatus.DRAFT || next == ClaimStatus.DIBATALKAN)
                && !user.id().equals(claim.getSubmittedBy())) {
            throw new ForbiddenException("Hanya pemilik klaim yang dapat membuka kembali atau membatalkan klaim");
        }
        validateTransition(claim, next);
        if (next == ClaimStatus.DIAJUKAN || next == ClaimStatus.DISETUJUI || next == ClaimStatus.DRAFT) {
            validateReservation(claim);
        }
        var timestamp = now();
        switch (next) {
            case DIAJUKAN -> claim.submit(timestamp);
            case DIVERIFIKASI -> claim.verify(timestamp);
            case DISETUJUI -> claim.approve(user.id(), timestamp);
            case DITOLAK -> claim.reject(rejectionReason(request), timestamp);
            case DRAFT -> claim.reopen(timestamp);
            case DIBATALKAN -> claim.cancel(timestamp);
        }
        logStatus(claim, user.id(), claim.getRejectionReason(), timestamp);
        return toResponse(claim);
    }
    @Override
    public Claim findClaim(CurrentUser user, String id) {
        Claim claim = findOwnedClaim(user, id);
        budgets.requireScope(user, claim.getBudgetId());
        return claim;
    }

    private Claim findOwnedClaim(CurrentUser user, String id) {
        Claim claim = claims.findById(id).orElseThrow(ClaimServiceImpl::claimNotFound);
        if (user.hasRole(Role.KEPALA_SPPG) && !user.id().equals(claim.getSubmittedBy())) {
            throw claimNotFound();
        }
        return claim;
    }

    @Override
    public Claim findDraft(CurrentUser user, String id) {
        Claim claim = findClaim(user, id);
        requireDraft(claim);
        return claim;
    }

    @Override
    public Claim lockDraft(CurrentUser user, String id) {
        lockClaimBudget(user, id);
        Claim claim = findOwnedClaim(user, id);
        requireDraft(claim);
        return claim;
    }
    private Budget lockClaimBudget(CurrentUser user, String id) {
        String budgetId = (user.hasRole(Role.KEPALA_SPPG)
                ? claims.findBudgetIdBySubmitter(id, user.id()) : claims.findBudgetId(id))
                .orElseThrow(ClaimServiceImpl::claimNotFound);
        budgets.requireScope(user, budgetId);
        return budgets.lockBudget(budgetId);
    }
    private static NotFoundException claimNotFound() {
        return new NotFoundException("Klaim tidak ditemukan");
    }

    private static void requireDraft(Claim claim) {
        if (claim.getStatus() != ClaimStatus.DRAFT) {
            throw new ConflictException("Klaim hanya dapat diubah saat berstatus DRAFT");
        }
    }

    @Override
    public void validateReservation(Claim claim) {
        var claimItems = items.findByClaimIdOrderById(claim.getId());
        if (claimItems.isEmpty()) {
            throw new BadRequestException("Klaim harus memiliki minimal satu item");
        }
        var byId = new HashMap<String, BudgetComponent>();
        var allocations = new HashMap<String, Long>();
        long total = 0L;
        for (var item : claimItems) {
            String id = item.getBudgetComponentId();
            var component = byId.computeIfAbsent(id, key -> components.getComponentForClaim(claim.getBudgetId(), key));
            long amount = ClaimItemServiceImpl.calculateAmount(component, item.getQuantity(), item.getUnitPrice());
            if (amount != item.getAmount()) {
                throw new ConflictException("Nilai item klaim tidak sesuai dengan kuantitas dan harga");
            }
            total = ClaimItemServiceImpl.replaceTotal(total, 0L, amount);
            allocations.merge(id, amount, (previous, added) -> ClaimItemServiceImpl.replaceTotal(previous, 0L, added));
        }
        if (total != claim.getTotalAmount()) {
            throw new ConflictException("Total klaim tidak sesuai dengan jumlah item");
        }
        allocations.forEach((id, amount) -> components.validateCapacity(byId.get(id), amount, "", claim.getId()));
    }

    private static void validateTransition(Claim claim, ClaimStatus next) {
        var current = claim.getStatus();
        boolean allowed = switch (current) {
            case DRAFT -> next == ClaimStatus.DIAJUKAN || next == ClaimStatus.DIBATALKAN;
            case DIAJUKAN -> next == ClaimStatus.DIVERIFIKASI || next == ClaimStatus.DIBATALKAN;
            case DIVERIFIKASI -> next == ClaimStatus.DISETUJUI || next == ClaimStatus.DITOLAK;
            case DITOLAK -> next == ClaimStatus.DRAFT;
            case DISETUJUI, DIBATALKAN -> false;
        };
        if (!allowed) {
            throw new ConflictException("Perubahan status klaim dari " + current + " ke " + next + " tidak diizinkan");
        }
        if ((next == ClaimStatus.DRAFT || next == ClaimStatus.DITOLAK) && claim.getRejectionCount() >= 3) {
            throw new ConflictException("Batas penolakan tercapai. Buat klaim baru");
        }
    }

    private static String rejectionReason(ChangeClaimStatusRequestDTO request) {
        if (request.rejectedReason() == null || request.rejectedReason().isBlank()) {
            throw new BadRequestException("Alasan penolakan wajib diisi");
        }
        return request.rejectedReason().strip();
    }

    private void logStatus(Claim claim, String actor, String reason, OffsetDateTime now) {
        history.save(new ClaimStatusLog(claim.getId(), claim.getStatus(), actor, reason, now));
    }

    private static void validateBudget(Budget budget, LocalDate date) {
        if (budget.getStatus() != BudgetStatus.AKTIF) {
            throw new BadRequestException("Anggaran klaim harus aktif");
        }
        if (date.isBefore(budget.getStartPeriod()) || date.isAfter(budget.getEndPeriod())) {
            throw new BadRequestException("Tanggal klaim harus berada dalam periode anggaran");
        }
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock.withZone(TimeConfig.ZONE)).truncatedTo(ChronoUnit.MICROS);
    }

    private static OffsetDateTime jakarta(OffsetDateTime value) {
        return value == null ? null : value.atZoneSameInstant(TimeConfig.ZONE).toOffsetDateTime();
    }

    private ClaimDetailResponseDTO toResponse(Claim c) {
        var claimItems = items.findByClaimIdOrderById(c.getId()).stream()
                .map(ClaimItemServiceImpl::toItemResponse).toList();
        var logs = history.findByClaimIdOrderById(c.getId()).stream().map(h -> new ClaimStatusLogResponseDTO(
                h.status(), h.actorId(), h.reason(), jakarta(h.occurredAt()))).toList();
        return new ClaimDetailResponseDTO(c.getId(), c.getBudgetId(), c.getClaimDate(), c.getTotalAmount(),
                c.getStatus(), c.getDescription(), c.getSubmittedBy(), jakarta(c.getSubmittedAt()), c.getApprovedBy(),
                jakarta(c.getApprovedAt()), c.getRejectionReason(), c.getRejectionCount(), jakarta(c.getCreatedAt()),
                jakarta(c.getUpdatedAt()), claimItems, logs);
    }
}
