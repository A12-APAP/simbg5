package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.DashboardResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.model.PaymentInvoice;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.PaymentInvoiceRepository;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.math.BigInteger;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private final Mbg2Client mbg2;
    private final BudgetRepository budgetRepository;
    private final PaymentInvoiceRepository invoiceRepository;

    public DashboardService(Mbg2Client mbg2, BudgetRepository budgetRepository,
                            PaymentInvoiceRepository invoiceRepository) {
        this.mbg2 = mbg2;
        this.budgetRepository = budgetRepository;
        this.invoiceRepository = invoiceRepository;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public DashboardResponseDTO getDashboard(CurrentUser user) {
        long schoolCount = mbg2.listSekolah().size();
        BigInteger totalBudget = budgetRepository.findAll().stream().map(Budget::getTotalBudget)
                .map(BigInteger::valueOf).reduce(BigInteger.ZERO, BigInteger::add);
        List<PaymentInvoice> invoices = user.hasRole(Role.KEPALA_SPPG)
                ? invoiceRepository.findByClaim_SubmittedByOrderByCreatedAtDescInvoiceNumberDesc(user.id())
                : invoiceRepository.findAll();
        BigInteger totalInvoices = invoices.stream().map(PaymentInvoice::getTotalAmount)
                .map(BigInteger::valueOf).reduce(BigInteger.ZERO, BigInteger::add);
        return new DashboardResponseDTO(schoolCount, totalBudget, invoices.size(), totalInvoices);
    }
}
