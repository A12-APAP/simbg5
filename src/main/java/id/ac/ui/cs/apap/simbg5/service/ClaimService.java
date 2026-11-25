package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.ForbiddenException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Anggaran;
import id.ac.ui.cs.apap.simbg5.model.AnggaranStatus;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.ClaimItem;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatusLog;
import id.ac.ui.cs.apap.simbg5.repository.AnggaranRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimStatusLogRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimService {

    private final ClaimRepository claims;
    private final ClaimItemRepository items;
    private final ClaimStatusLogRepository history;
    private final AnggaranRepository budgets;
    private final SequenceIdGenerator ids;
    private final ClaimFinancialIntegrity finance;
    private final Clock clock;

    public ClaimService(ClaimRepository claims, ClaimItemRepository items, ClaimStatusLogRepository history,
                        AnggaranRepository budgets, SequenceIdGenerator ids, ClaimFinancialIntegrity finance,
                        Clock clock) {
        this.claims = claims;
        this.items = items;
        this.history = history;
        this.budgets = budgets;
        this.ids = ids;
        this.finance = finance;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<ClaimDtos.Summary> list(CurrentUser user) {
        var rows = user.hasRole(Role.KEPALA_SPPG)
                ? claims.findBySubmittedByOrderByCreatedAtDescIdDesc(user.id())
                : claims.findAllByOrderByCreatedAtDescIdDesc();
        return rows.stream().map(c -> new ClaimDtos.Summary(c.getId(), c.getAnggaranId(), c.getClaimDate(),
                c.getTotalClaim(), c.getStatus())).toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ClaimDtos.Detail detail(CurrentUser user, String id) {
        return render(findScoped(user, id));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ClaimDtos.Detail create(CurrentUser user, ClaimDtos.Create request) {
        if (user.hasRole(Role.KEPALA_SPPG)) {
            throw new ForbiddenException("Cakupan anggaran untuk pengajuan Kepala SPPG belum ditetapkan");
        }
        Anggaran budget = lockBudget(request.anggaranId());
        validateBudget(budget, request.claimDate());
        var timestamp = now();
        Claim claim = claims.saveAndFlush(new Claim(ids.next("CLM", "claim_id_seq"), budget.getId(),
                request.claimDate(), request.description(), user.id(), timestamp));
        log(claim, user.id(), null, timestamp);
        return render(claim);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ClaimDtos.Detail update(CurrentUser user, String id, ClaimDtos.Edit request) {
        Anggaran budget = lockBudget(parentOf(id));
        Claim claim = findScoped(user, id);
        requireDraft(claim);
        validateBudget(budget, request.claimDate());
        claim.edit(request.claimDate(), request.description(), now());
        return render(claim);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ClaimDtos.Item addItem(CurrentUser user, String claimId, ClaimDtos.ItemRequest request) {
        Claim claim = lockAndFind(user, claimId);
        requireDraft(claim);
        return saveItem(claim, newItem(claim), request, now());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ClaimDtos.Item updateItem(CurrentUser user, String claimId, String id, ClaimDtos.ItemRequest request) {
        Claim claim = lockAndFind(user, claimId);
        requireDraft(claim);
        return saveItem(claim, findItem(claimId, id), request, now());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void deleteItem(CurrentUser user, String claimId, String id) {
        Claim claim = lockAndFind(user, claimId);
        requireDraft(claim);
        ClaimItem item = findItem(claimId, id);
        long total = ClaimFinancialIntegrity.replaceTotal(claim.getTotalClaim(), item.getAmount(), 0L);
        claim.recalculate(total, now());
        items.delete(item);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ClaimDtos.Detail process(CurrentUser user, String id, ClaimDtos.StatusRequest request) {
        Claim claim = lockAndFind(user, id);
        ClaimStatus next = request.status();
        validateTransition(claim, next);
        if (next == ClaimStatus.DIAJUKAN || next == ClaimStatus.DISETUJUI || next == ClaimStatus.DRAFT) {
            finance.validateReservation(claim);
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
        log(claim, user.id(), claim.getRejectedReason(), timestamp);
        return render(claim);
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

    private static String rejectionReason(ClaimDtos.StatusRequest request) {
        if (request.rejectedReason() == null || request.rejectedReason().isBlank()) {
            throw new BadRequestException("Alasan penolakan wajib diisi");
        }
        return request.rejectedReason().strip();
    }

    private ClaimDtos.Item saveItem(Claim claim, ClaimItem item, ClaimDtos.ItemRequest request, OffsetDateTime now) {
        var line = finance.validateLine(claim.getAnggaranId(), request, item.getId());
        long total = ClaimFinancialIntegrity.replaceTotal(claim.getTotalClaim(), item.getAmount(), line.amount());
        item.edit(request.budgetComponentId(), request.description().strip(), line.quantity(), line.price(),
                line.amount());
        var saved = items.saveAndFlush(item);
        claim.recalculate(total, now);
        return itemResponse(saved);
    }

    private ClaimItem newItem(Claim claim) {
        return new ClaimItem(ids.next("CLI", "claim_item_id_seq"), claim);
    }

    private ClaimItem findItem(String claimId, String id) {
        return items.findByIdAndClaimId(id, claimId)
                .orElseThrow(() -> new NotFoundException("Item klaim tidak ditemukan"));
    }

    private void log(Claim claim, String actor, String reason, OffsetDateTime now) {
        history.save(new ClaimStatusLog(claim.getId(), claim.getStatus(), actor, reason, now));
    }

    private Anggaran lockBudget(String id) {
        return budgets.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Anggaran tidak ditemukan"));
    }

    private String parentOf(String claimId) {
        return claims.findBudgetId(claimId).orElseThrow(ClaimService::claimNotFound);
    }

    private Claim lockAndFind(CurrentUser user, String id) {
        lockBudget(parentOf(id));
        return findScoped(user, id);
    }

    private Claim findScoped(CurrentUser user, String id) {
        return claims.findById(id).filter(c -> !user.hasRole(Role.KEPALA_SPPG) || user.id().equals(c.getSubmittedBy()))
                .orElseThrow(ClaimService::claimNotFound);
    }

    private static NotFoundException claimNotFound() {
        return new NotFoundException("Klaim tidak ditemukan");
    }

    private static void requireDraft(Claim claim) {
        if (claim.getStatus() != ClaimStatus.DRAFT) {
            throw new ConflictException("Klaim hanya dapat diubah saat berstatus DRAFT");
        }
    }

    private static void validateBudget(Anggaran budget, LocalDate date) {
        if (budget.getStatus() != AnggaranStatus.AKTIF) {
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

    private ClaimDtos.Detail render(Claim c) {
        var claimItems = items.findByClaimIdOrderById(c.getId()).stream().map(ClaimService::itemResponse).toList();
        var logs = history.findByClaimIdOrderById(c.getId()).stream()
                .map(h -> new ClaimDtos.History(h.getStatus(), h.getActorId(), h.getReason(),
                        jakarta(h.getOccurredAt())))
                .toList();
        return new ClaimDtos.Detail(c.getId(), c.getAnggaranId(), c.getClaimDate(), c.getTotalClaim(), c.getStatus(),
                c.getDescription(), c.getSubmittedBy(), jakarta(c.getSubmittedAt()), c.getApprovedBy(),
                jakarta(c.getApprovedAt()), c.getRejectedReason(), c.getRejectionCount(), jakarta(c.getCreatedAt()),
                jakarta(c.getUpdatedAt()), claimItems, logs);
    }

    private static ClaimDtos.Item itemResponse(ClaimItem item) {
        return new ClaimDtos.Item(item.getId(), item.getBudgetComponentId(), item.getDescription(), item.getQuantity(),
                item.getUnitPrice(), item.getAmount());
    }
}
