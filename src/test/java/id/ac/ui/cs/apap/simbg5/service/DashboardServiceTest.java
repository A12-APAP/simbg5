package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.query.dashboard.DashboardServiceImpl;
import id.ac.ui.cs.apap.simbg5.query.dashboard.DashboardService;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.dto.response.school.SchoolResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.paymentinvoice.InvoiceDashboardTotals;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.math.BigInteger;
import java.util.List;
import org.junit.jupiter.api.Test;

class DashboardServiceTest {

    @Test
    void aggregatesRealTotalsAndUsesOwnInvoiceScopeForHead() {
        var mbg2 = mock(Mbg2Client.class);
        var budgets = mock(BudgetService.class);
        var invoices = mock(PaymentInvoiceService.class);
        DashboardService service = new DashboardServiceImpl(mbg2, budgets, invoices);
        var admin = new CurrentUser("ADMIN", "admin", "Admin", Role.ADMIN, null);
        var head = new CurrentUser("HEAD", "head", "Head", Role.KEPALA_SPPG, null);
        when(mbg2.listSekolah()).thenReturn(List.of(new SchoolResponseDTO("SKL1", "SD", "SD", "Jalan")));
        when(budgets.getTotalBudgetAmount()).thenReturn(BigInteger.valueOf(Long.MAX_VALUE).shiftLeft(1));
        when(invoices.getDashboardTotals(admin)).thenReturn(new InvoiceDashboardTotals(2, BigInteger.valueOf(100)));
        when(invoices.getDashboardTotals(head)).thenReturn(new InvoiceDashboardTotals(1, BigInteger.valueOf(50)));

        var overall = service.getDashboard(admin);
        assertThat(overall.schoolCount()).isEqualTo(1);
        assertThat(overall.totalBudgetAmount()).isEqualTo(BigInteger.valueOf(Long.MAX_VALUE).shiftLeft(1));
        assertThat(overall.totalInvoiceAmount()).isEqualTo(BigInteger.valueOf(100));
        var own = service.getDashboard(head);
        assertThat(own.totalInvoiceAmount()).isEqualTo(BigInteger.valueOf(50));
        assertThat(own.invoiceCount()).isEqualTo(1);
    }
}
