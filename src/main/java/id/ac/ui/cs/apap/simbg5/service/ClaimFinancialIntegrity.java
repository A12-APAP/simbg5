package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.dto.ClaimDtos.AddClaimItemRequestDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.model.BudgetComponent;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.model.ClaimItem;
import id.ac.ui.cs.apap.simbg5.model.ClaimStatus;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import java.util.HashMap;
import org.springframework.stereotype.Service;

@Service
public class ClaimFinancialIntegrity implements ComponentUsagePolicy {

    private final ClaimItemRepository items;
    private final BudgetComponentRepository components;

    public ClaimFinancialIntegrity(ClaimItemRepository items, BudgetComponentRepository components) {
        this.items = items;
        this.components = components;
    }

    Line validateLine(String budgetId, AddClaimItemRequestDTO request, String excludedId) {
        var component = component(budgetId, request.budgetComponentId());
        final int quantity;
        final long price;
        try {
            quantity = request.quantity().intValueExact();
            price = request.unitPrice().longValueExact();
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Kuantitas, harga dan nilai item harus bulat dalam rentang yang didukung");
        }
        long amount = lineAmount(component, quantity, price);
        verifyCapacity(component.getAllocatedAmount(), amount, usage(component.getId(), excludedId, "").getAmount());
        return new Line(quantity, price, amount);
    }

    void validateReservation(Claim claim) {
        var claimItems = items.findByClaimIdOrderById(claim.getId());
        if (claimItems.isEmpty()) {
            throw new BadRequestException("Klaim harus memiliki minimal satu item");
        }
        var byId = new HashMap<String, BudgetComponent>();
        var allocations = new HashMap<String, Long>();
        long total = 0L;
        for (var item : claimItems) {
            String componentId = item.getBudgetComponentId();
            var component = byId.computeIfAbsent(componentId, id -> component(claim.getBudgetId(), id));
            long amount = checkedAmount(component, item);
            total = replaceTotal(total, 0L, amount);
            allocations.merge(componentId, amount, (previous, added) -> replaceTotal(previous, 0L, added));
        }
        if (total != claim.getTotalAmount()) {
            throw new ConflictException("Total klaim tidak sesuai dengan jumlah item");
        }
        allocations.forEach((id, amount) -> verifyCapacity(byId.get(id).getAllocatedAmount(), amount,
                usage(id, "", claim.getId()).getAmount()));
    }

    private BudgetComponent component(String budgetId, String componentId) {
        return components.findByIdAndBudget_Id(componentId, budgetId)
                .orElseThrow(() -> new BadRequestException("Komponen tidak terdaftar pada anggaran klaim"));
    }

    private static long checkedAmount(BudgetComponent component, ClaimItem item) {
        long amount = lineAmount(component, item.getQuantity(), item.getUnitPrice());
        if (amount != item.getAmount()) {
            throw new ConflictException("Nilai item klaim tidak sesuai dengan kuantitas dan harga");
        }
        return amount;
    }

    private static long lineAmount(BudgetComponent component, int quantity, long price) {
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

    @Override
    public void validateUpdate(String componentId, long newAllocation, long newMaxRate) {
        var usage = usage(componentId, "", "");
        verifyCapacity(newAllocation, 0L, usage.getAmount());
        // Released claims still retain their historical unit prices.
        if (newMaxRate < usage.getMaxUnitPrice()) {
            throw new BadRequestException("Tarif maksimum tidak boleh lebih kecil dari harga item yang tersimpan");
        }
    }

    private ClaimItemRepository.Usage usage(String componentId, String excludedId, String excludedClaimId) {
        return items.usage(componentId, excludedId, excludedClaimId, ClaimStatus.RESERVING);
    }

    private static void verifyCapacity(long allocation, long requested, long reserved) {
        if (reserved > allocation || requested > allocation - reserved) {
            throw new ConflictException("Nilai klaim melebihi sisa alokasi komponen");
        }
    }

    record Line(int quantity, long price, long amount) {
    }
}
