package id.ac.ui.cs.apap.simbg5.query.dashboard;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.dashboard.DashboardResponseDTO;
import id.ac.ui.cs.apap.simbg5.service.BudgetService;
import id.ac.ui.cs.apap.simbg5.service.PaymentInvoiceService;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardServiceImpl implements DashboardService {

    private final Mbg2Client mbg2;
    private final BudgetService budgets;
    private final PaymentInvoiceService invoices;

    public DashboardServiceImpl(Mbg2Client mbg2, BudgetService budgets,
                                PaymentInvoiceService invoices) {
        this.mbg2 = mbg2;
        this.budgets = budgets;
        this.invoices = invoices;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    @Override
    public DashboardResponseDTO getDashboard(CurrentUser user) {
        long schoolCount = mbg2.listSekolah().size();
        var totalBudget = budgets.getTotalBudgetAmount();
        var invoiceTotals = invoices.getDashboardTotals(user);
        return new DashboardResponseDTO(schoolCount, totalBudget, invoiceTotals.invoiceCount(),
                invoiceTotals.totalAmount());
    }
}
