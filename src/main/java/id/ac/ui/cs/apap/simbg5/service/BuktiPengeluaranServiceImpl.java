package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO.Download;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO.ListResponse;
import id.ac.ui.cs.apap.simbg5.dto.response.buktipengeluaran.BuktiPengeluaranResponseDTO.UploadPolicy;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.exception.ServiceUnavailableException;
import id.ac.ui.cs.apap.simbg5.model.BuktiPengeluaran;
import id.ac.ui.cs.apap.simbg5.repository.BuktiPengeluaranRepository;
import id.ac.ui.cs.apap.simbg5.repository.ClaimItemRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLConnection;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class BuktiPengeluaranServiceImpl implements BuktiPengeluaranService {

    private final ClaimService claims;
    private final ClaimItemRepository items;
    private final BuktiPengeluaranRepository repository;
    private final SequenceIdGenerator ids;
    private final Clock clock;
    private final TransactionTemplate writes;
    private final int maxBytes;
    private final Set<String> allowedTypes;

    public BuktiPengeluaranServiceImpl(ClaimService claims, ClaimItemRepository items,
                                       BuktiPengeluaranRepository repository, SequenceIdGenerator ids, Clock clock,
                                       PlatformTransactionManager transactions,
                                       @Value("${simbg.bukti-pengeluaran.max-bytes:0}") int maxBytes,
                                       @Value("${simbg.bukti-pengeluaran.allowed-types:}") String allowedTypes) {
        this.claims = claims;
        this.items = items;
        this.repository = repository;
        this.ids = ids;
        this.clock = clock;
        this.writes = new TransactionTemplate(transactions);
        this.writes.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        this.maxBytes = maxBytes;
        this.allowedTypes = Arrays.stream(allowedTypes.split(",")).map(String::trim)
                .filter(type -> !type.isEmpty()).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    public ListResponse list(CurrentUser user, String claimId, String itemId) {
        claims.findClaim(user, claimId);
        requireItem(claimId, itemId);
        List<BuktiPengeluaranResponseDTO> documents = repository.findMetadata(itemId).stream()
                .map(row -> new BuktiPengeluaranResponseDTO(row.getId(), row.getClaimItemId(), row.getNamaFile(),
                        row.getFileUrl(), row.getTipeFile(), row.getUploadedBy(), row.getCreatedAt()))
                .toList();
        return new ListResponse(documents, uploadPolicy());
    }

    @Override
    public Download download(CurrentUser user, String claimId, String itemId, String id) {
        claims.findClaim(user, claimId);
        requireItem(claimId, itemId);
        BuktiPengeluaran bukti = repository.findByIdAndClaimItemId(id, itemId)
                .orElseThrow(() -> new NotFoundException("Bukti pengeluaran tidak ditemukan"));
        return new Download(bukti.getNamaFile(), bukti.getTipeFile(), bukti.getContent());
    }

    @Override
    public BuktiPengeluaranResponseDTO upload(
            CurrentUser user, String claimId, String itemId, String namaFile, InputStream file) {
        claims.findDraft(user, claimId);
        requireItem(claimId, itemId);
        if (uploadPolicy() == null) {
            throw new ServiceUnavailableException("Kebijakan unggah bukti pengeluaran belum dikonfigurasi");
        }
        validateFileName(namaFile);
        byte[] content = readFile(file);
        String tipeFile = detectFileType(content);
        if (tipeFile == null || !allowedTypes.contains(tipeFile)) {
            throw new BadRequestException("Format bukti pengeluaran tidak diizinkan");
        }

        return writes.execute(status -> {
            claims.lockDraft(user, claimId);
            requireItem(claimId, itemId);
            String id = ids.next("BPE", "bukti_pengeluaran_id_seq");
            String fileUrl = "/api/claim/" + claimId + "/item/" + itemId + "/bukti-pengeluaran/" + id;
            OffsetDateTime now = OffsetDateTime.now(clock.withZone(TimeConfig.ZONE)).truncatedTo(ChronoUnit.MICROS);
            BuktiPengeluaran bukti = new BuktiPengeluaran(id, itemId, namaFile, fileUrl, tipeFile, user.id(), now,
                    content);
            BuktiPengeluaran saved = repository.saveAndFlush(bukti);
            return new BuktiPengeluaranResponseDTO(saved.getId(), saved.getClaimItemId(), saved.getNamaFile(),
                    saved.getFileUrl(), saved.getTipeFile(), saved.getUploadedBy(), saved.getCreatedAt());
        });
    }

    private void requireItem(String claimId, String itemId) {
        if (!items.existsByIdAndClaimId(itemId, claimId)) {
            throw new NotFoundException("Item klaim tidak ditemukan");
        }
    }

    private UploadPolicy uploadPolicy() {
        if (maxBytes <= 0 || maxBytes == Integer.MAX_VALUE || allowedTypes.isEmpty()) {
            return null;
        }
        return new UploadPolicy(maxBytes, allowedTypes);
    }

    private static void validateFileName(String name) {
        if (name.isBlank() || name.length() > 255 || name.contains("/") || name.contains("\\")
                || name.codePoints().anyMatch(Character::isISOControl)) {
            throw new BadRequestException("Nama file bukti pengeluaran tidak valid");
        }
    }

    private byte[] readFile(InputStream file) {
        byte[] content;
        try {
            content = file.readNBytes(maxBytes + 1);
        } catch (IOException ex) {
            throw new BadRequestException("Bukti pengeluaran gagal dibaca");
        }
        if (content.length == 0 || content.length > maxBytes) {
            throw new BadRequestException("Ukuran bukti pengeluaran tidak diizinkan");
        }
        return content;
    }

    private static String detectFileType(byte[] content) {
        if (content.length > 5 && "%PDF-".equals(new String(content, 0, 5, StandardCharsets.US_ASCII))) {
            return "application/pdf";
        }
        try {
            return URLConnection.guessContentTypeFromStream(new ByteArrayInputStream(content));
        } catch (IOException ex) {
            throw new BadRequestException("Format bukti pengeluaran tidak dapat dibaca");
        }
    }
}
