package id.ac.ui.cs.apap.simbg5.client;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface Mbg4Client {

    List<PurchaseOrder> listEligibleOrders(String dapurId, LocalDate from, LocalDate to);

    PurchaseOrder requireEligibleOrder(String id);

    record PurchaseOrder(String id, String dapurId, String pemasok, LocalDate tanggalPesanan, String status,
                         List<ReceivedLine> detail, long totalNilaiDiterima) {
    }

    record ReceivedLine(String id, String bahanBakuId, String namaBahan, BigDecimal jumlahDiterima,
                        long hargaSatuan, long nilaiDiterima) {
    }
}
