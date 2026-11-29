package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.request.claimitem.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.claimitem.ClaimItemResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.ClaimItem;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ClaimItemServiceImpl implements ClaimItemService {

    private final ClaimItemRepository items;
    private final ClaimService claims;
    private final SequenceIdGenerator ids;
    private final BudgetComponentService components;
    private final Clock clock;

    public ClaimItemServiceImpl(ClaimItemRepository items, ClaimService claims, SequenceIdGenerator ids,
                                BudgetComponentService components, Clock clock) {
        this.items = items;
        this.claims = claims;
        this.ids = ids;
        this.components = components;
        this.clock = clock;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public List<ClaimItemResponseDTO> getClaimItems(CurrentUser user, String claimId) {
        claims.findClaim(user, claimId);
        return items.findByClaimIdOrderById(claimId).stream()
                .map(ClaimItemServiceImpl::toItemResponse).toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public ClaimItemResponseDTO getClaimItem(CurrentUser user, String claimId, String itemId) {
        claims.findClaim(user, claimId);
        return toItemResponse(findItem(claimId, itemId));
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public ClaimItemResponseDTO addItem(CurrentUser user, String claimId, AddClaimItemRequestDTO request) {
        Claim claim = claims.lockDraft(user, claimId);
        return saveClaimItem(claim, newItem(claim), request, now());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public ClaimItemResponseDTO updateItem(CurrentUser user, String claimId, String id,
            AddClaimItemRequestDTO request) {
        Claim claim = claims.lockDraft(user, claimId);
        return saveClaimItem(claim, findItem(claimId, id), request, now());
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    @Override
    public void deleteItem(CurrentUser user, String claimId, String id) {
        Claim claim = claims.lockDraft(user, claimId);
        ClaimItem item = findItem(claimId, id);
        long total = replaceTotal(claim.getTotalAmount(), item.getAmount(), 0L);
        claim.recalculate(total, now());
        items.delete(item);
    }

    private ClaimItemResponseDTO saveClaimItem(Claim claim, ClaimItem item, AddClaimItemRequestDTO request,
            OffsetDateTime now) {
        BudgetComponent component = components.getComponentForClaim(claim.getBudgetId(), request.budgetComponentId());
        int quantity;
        long price;
        try {
            quantity = request.quantity().intValueExact();
            price = request.unitPrice().longValueExact();
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Kuantitas, harga dan nilai item harus bulat dalam rentang yang didukung");
        }
        long amount = calculateAmount(component, quantity, price);
        components.validateCapacity(component, amount, item.getId(), "");
        long total = replaceTotal(claim.getTotalAmount(), item.getAmount(), amount);
        item.edit(component.getId(), request.description().strip(), quantity, price, amount);
        var saved = items.saveAndFlush(item);
        claim.recalculate(total, now);
        return toItemResponse(saved);
    }

    static long calculateAmount(BudgetComponent component, int quantity, long price) {
        if (quantity <= 0 || price <= 0 || price > component.getMaxRate()) {
            throw new BadRequestException("Kuantitas dan harga harus positif serta harga tidak boleh melebihi tarif");
        }
        try {
            return Math.multiplyExact(quantity, price);
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Nilai item klaim di luar rentang Rupiah yang didukung");
        }
    }

    static long replaceTotal(long total, long previous, long replacement) {
        try {
            return Math.addExact(Math.subtractExact(total, previous), replacement);
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Total klaim di luar rentang Rupiah yang didukung");
        }
    }

    private ClaimItem newItem(Claim claim) {
        return new ClaimItem(ids.next("CLI", "claim_item_id_seq"), claim);
    }

    private ClaimItem findItem(String claimId, String id) {
        return items.findByIdAndClaimId(id, claimId)
                .orElseThrow(() -> new NotFoundException("Item klaim tidak ditemukan"));
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock.withZone(TimeConfig.ZONE)).truncatedTo(ChronoUnit.MICROS);
    }

    static ClaimItemResponseDTO toItemResponse(ClaimItem item) {
        return new ClaimItemResponseDTO(item.getId(), item.getBudgetComponentId(), item.getDescription(),
                item.getQuantity(),
                item.getUnitPrice(), item.getAmount());
    }
}
