package id.ac.ui.cs.apap.simbg5.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.BuktiPengeluaran;
import id.ac.ui.cs.apap.simbg5.model.Claim;
import id.ac.ui.cs.apap.simbg5.repository.BuktiPengeluaranRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import id.ac.ui.cs.apap.simbg5.security.Role;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

class BuktiPengeluaranServiceTest {

    private static final CurrentUser USER = new CurrentUser("KEPALA-1", "user", "Kepala", Role.KEPALA_SPPG, "DPR1");
    private static final String CLAIM = "CLM1";
    private static final String ITEM = "CLI1";
    private static final String EVIDENCE = "BPE0001";
    private static final String PDF_TYPE = "application/pdf";
    private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-11-27T08:00:00+07:00");
    private static final byte[] PDF = "%PDF-1.4\ncontents".getBytes(StandardCharsets.US_ASCII);

    private final ClaimService claims = mock(ClaimService.class);
    private final ClaimItemRepository items = mock(ClaimItemRepository.class);
    private final BuktiPengeluaranRepository repository = mock(BuktiPengeluaranRepository.class);
    private final SequenceIdGenerator ids = mock(SequenceIdGenerator.class);
    private final PlatformTransactionManager transactions = mock(PlatformTransactionManager.class);
    private final Claim draft = new Claim(CLAIM, "ANG1", NOW.toLocalDate(), null, USER.id(), NOW);

    @BeforeEach
    void existingItem() {
        when(claims.findClaim(USER, CLAIM)).thenReturn(draft);
        when(items.existsByIdAndClaimId(ITEM, CLAIM)).thenReturn(true);
    }

    @Test
    void uploadUsesDetectedFormatAndServerControlledMetadata() {
        when(claims.lockDraft(USER, CLAIM)).thenReturn(draft);
        when(transactions.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(ids.next("BPE", "bukti_pengeluaran_id_seq")).thenReturn(EVIDENCE);
        when(repository.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));

        var service = service(64, PDF_TYPE);
        var saved = service.upload(USER, CLAIM, ITEM, "receipt.pdf", file(PDF));
        assertThat(saved.id()).isEqualTo(EVIDENCE);
        assertThat(saved.uploadedBy()).isEqualTo(USER.id());
        assertThat(saved.createdAt()).isEqualTo(NOW);
        assertThat(saved.tipeFile()).isEqualTo(PDF_TYPE);
        assertThat(saved.fileUrl()).isEqualTo("/api/claim/CLM1/item/CLI1/bukti-pengeluaran/BPE0001");
        verify(claims).lockDraft(USER, CLAIM);
    }

    @Test
    void uploadRequiresTheGroupPolicyAndRejectsInvalidDocumentsBeforeLocking() {
        assertThatThrownBy(() -> service(0, "").upload(USER, CLAIM, ITEM, "receipt.pdf", file(PDF)))
                .isInstanceOf(ServiceUnavailableException.class);
        assertThat(service(64, "").list(USER, CLAIM, ITEM).uploadPolicy()).isNull();
        var service = service(64, PDF_TYPE);
        assertThatThrownBy(() -> service.upload(USER, CLAIM, ITEM, "../receipt.pdf", file(PDF)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.upload(USER, CLAIM, ITEM, "receipt.pdf", file(new byte[0])))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.upload(USER, CLAIM, ITEM, "receipt.pdf", file(new byte[65])))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.upload(USER, CLAIM, ITEM, "receipt.pdf", file(new byte[] {1, 2, 3})))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(ids, transactions);
    }

    @Test
    void uploadRechecksTheStatusAfterAcquiringTheLock() {
        var tx = new SimpleTransactionStatus();
        when(transactions.getTransaction(any())).thenReturn(tx);
        when(claims.lockDraft(USER, CLAIM)).thenThrow(ConflictException.class);

        assertThatThrownBy(() -> service(64, PDF_TYPE).upload(USER, CLAIM, ITEM, "receipt.pdf", file(PDF)))
                .isInstanceOf(ConflictException.class);
        verify(transactions).rollback(tx);
        verifyNoInteractions(repository, ids);
    }

    @Test
    void listAndDownloadAreBoundToTheClaimItem() {
        var bukti = new BuktiPengeluaran(EVIDENCE, ITEM, "receipt.pdf", "/evidence", PDF_TYPE, USER.id(), NOW, PDF);
        var metadata = new BuktiPengeluaranResponseDTO(EVIDENCE, ITEM, "receipt.pdf", "/evidence",
                PDF_TYPE, USER.id(), NOW);
        var row = mock(BuktiPengeluaranRepository.Metadata.class);
        when(row.getId()).thenReturn(EVIDENCE);
        when(row.getClaimItemId()).thenReturn(ITEM);
        when(row.getNamaFile()).thenReturn("receipt.pdf");
        when(row.getFileUrl()).thenReturn("/evidence");
        when(row.getTipeFile()).thenReturn(PDF_TYPE);
        when(row.getUploadedBy()).thenReturn(USER.id());
        when(row.getCreatedAt()).thenReturn(NOW);
        when(repository.findMetadata(ITEM)).thenReturn(List.of(row));
        when(repository.findByIdAndClaimItemId(EVIDENCE, ITEM)).thenReturn(Optional.of(bukti));
        var service = service(64, PDF_TYPE);

        assertThat(service.list(USER, CLAIM, ITEM).documents()).containsExactly(metadata);
        assertThat(service.download(USER, CLAIM, ITEM, EVIDENCE).content()).containsExactly(PDF);
        assertThatThrownBy(() -> service.download(USER, CLAIM, ITEM, "missing"))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> service.list(USER, CLAIM, "other")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void returnsBadRequestWhenTheUploadStreamClosesMidRead() {
        var broken = new java.io.InputStream() {
            @Override
            public int read() throws java.io.IOException {
                throw new java.io.IOException("Connection closed");
            }
        };
        assertThatThrownBy(() -> service(64, PDF_TYPE).upload(USER, CLAIM, ITEM, "receipt.pdf", broken))
                .isInstanceOf(BadRequestException.class).hasMessage("Bukti pengeluaran gagal dibaca");
        verifyNoInteractions(repository, ids, transactions);
    }

    private BuktiPengeluaranService service(int maxBytes, String types) {
        Clock clock = Clock.fixed(NOW.toInstant(), NOW.getOffset());
        return new BuktiPengeluaranServiceImpl(claims, items, repository, ids, clock, transactions, maxBytes, types);
    }

    private static ByteArrayInputStream file(byte[] content) {
        return new ByteArrayInputStream(content);
    }

    @Test
    void detectFileTypeHandlesIOException() {
        try (MockedStatic<URLConnection> mocked =
                     Mockito.mockStatic(URLConnection.class)) {

            mocked.when(() ->
                    URLConnection.guessContentTypeFromStream(
                            Mockito.any(InputStream.class)))
                    .thenThrow(new IOException("Simulated I/O failure"));

            BadRequestException exception = assertThrows(
                    BadRequestException.class,
                    () -> ReflectionTestUtils.invokeMethod(
                            BuktiPengeluaranServiceImpl.class,
                            "detectFileType",
                            new byte[] {1, 2, 3, 4, 5, 6}
                    )
            );

            assertEquals(
                    "Format bukti pengeluaran tidak dapat dibaca",
                    exception.getMessage()
            );
        }
    }
}
