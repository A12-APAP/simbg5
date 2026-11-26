package id.ac.ui.cs.apap.simbg5.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.model.Budget;
import id.ac.ui.cs.apap.simbg5.model.PaymentInvoice;
import id.ac.ui.cs.apap.simbg5.repository.BudgetRepository;
import id.ac.ui.cs.apap.simbg5.repository.PaymentInvoiceRepository;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.math.BigInteger;
import java.util.List;
import org.junit.jupiter.api.Test;

class DashboardServiceTest {

    @Test
    void aggregatesRealTotalsAndUsesOwnInvoiceScopeForHead() {
        var mbg2 = mock(Mbg2Client.class);
        var budgets = mock(BudgetRepository.class);
        var invoices = mock(PaymentInvoiceRepository.class);
        var budget = mock(Budget.class);
        var invoice = mock(PaymentInvoice.class);
        var service = new DashboardService(mbg2, budgets, invoices);
        var admin = new CurrentUser("ADMIN", "admin", "Admin", Role.ADMIN, null);
        var head = new CurrentUser("HEAD", "head", "Head", Role.KEPALA_SPPG, null);
        when(mbg2.listSekolah()).thenReturn(List.of(new SchoolResponseDTO("SKL1", "SD", "SD", "Jalan")));
        when(budget.getTotalBudget()).thenReturn(Long.MAX_VALUE);
        when(budgets.findAll()).thenReturn(List.of(budget, budget));
        when(invoice.getTotalAmount()).thenReturn(50L);
        when(invoices.findAll()).thenReturn(List.of(invoice, invoice));
        when(invoices.findByClaim_SubmittedByOrderByCreatedAtDescInvoiceNumberDesc("HEAD"))
                .thenReturn(List.of(invoice));

        var overall = service.getDashboard(admin);
        assertThat(overall.schoolCount()).isEqualTo(1);
        assertThat(overall.totalBudgetAmount()).isEqualTo(BigInteger.valueOf(Long.MAX_VALUE).shiftLeft(1));
        assertThat(overall.totalInvoiceAmount()).isEqualTo(BigInteger.valueOf(100));
        var own = service.getDashboard(head);
        assertThat(own.totalInvoiceAmount()).isEqualTo(BigInteger.valueOf(50));
        assertThat(own.invoiceCount()).isEqualTo(1);
    }
}
