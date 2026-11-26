package id.ac.ui.cs.apap.simbg5.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import lombok.Getter;

@Entity
@Getter
public class ClaimItem {

    @Id
    private String id;

    @Column(nullable = false, updatable = false)
    private String claimId;

    @Column(name = "anggaran_id", nullable = false, updatable = false)
    private String budgetId;

    private String budgetComponentId;
    private String description;
    private int quantity;
    private long unitPrice;
    private long amount;

    protected ClaimItem() {
    }

    public ClaimItem(String id, Claim claim) {
        this.id = id;
        this.claimId = claim.getId();
        this.budgetId = claim.getBudgetId();
    }

    public void edit(String componentId, String notes, int newQuantity, long price, long newAmount) {
        budgetComponentId = componentId;
        description = notes;
        quantity = newQuantity;
        unitPrice = price;
        amount = newAmount;
    }
}
