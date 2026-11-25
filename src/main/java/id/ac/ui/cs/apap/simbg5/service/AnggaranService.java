package id.ac.ui.cs.apap.simbg5.service;

import id.ac.ui.cs.apap.simbg5.client.Mbg2Client;
import id.ac.ui.cs.apap.simbg5.config.TimeConfig;
import id.ac.ui.cs.apap.simbg5.dto.AnggaranRequest;
import id.ac.ui.cs.apap.simbg5.dto.AnggaranResponse;
import id.ac.ui.cs.apap.simbg5.dto.SekolahResponse;
import id.ac.ui.cs.apap.simbg5.exception.BadRequestException;
import id.ac.ui.cs.apap.simbg5.exception.NotFoundException;
import id.ac.ui.cs.apap.simbg5.model.Anggaran;
import id.ac.ui.cs.apap.simbg5.repository.AnggaranRepository;
import id.ac.ui.cs.apap.simbg5.repository.BudgetComponentRepository;
import id.ac.ui.cs.apap.simbg5.repository.SequenceIdGenerator;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

@Service
public class AnggaranService {

    private final AnggaranRepository budgets;
    private final BudgetComponentRepository components;
    private final SequenceIdGenerator ids;
    private final Mbg2Client mbg2;
    private final Clock clock;

    public AnggaranService(AnggaranRepository budgets, BudgetComponentRepository components,
                           SequenceIdGenerator ids, Mbg2Client mbg2, Clock clock) {
        this.budgets = budgets;
        this.components = components;
        this.ids = ids;
        this.mbg2 = mbg2;
        this.clock = clock;
    }

    public List<AnggaranResponse> list() {
        var rows = budgets.findAll(Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        if (rows.isEmpty()) {
            return List.of();
        }
        var schools = mbg2.listSekolah().stream()
                .collect(Collectors.toMap(SekolahResponse::id, SekolahResponse::nama));
        var allocations = components.totalAllocatedForBudgets(rows.stream().map(Anggaran::getId).toList()).stream()
                .collect(Collectors.toMap(BudgetComponentRepository.AllocationTotal::getBudgetId,
                        BudgetComponentRepository.AllocationTotal::getAllocatedAmount));
        return rows.stream().map(budget -> toResponse(budget, schools.get(budget.getSekolahId()),
                allocations.getOrDefault(budget.getId(), 0L))).toList();
    }

    public AnggaranResponse detail(String id) {
        Anggaran budget = budgets.findById(id)
                .orElseThrow(() -> new NotFoundException("Anggaran tidak ditemukan"));
        var schoolName = mbg2.findSekolah(budget.getSekolahId()).map(SekolahResponse::nama).orElse(null);
        return toResponse(budget, schoolName, components.totalAllocated(id));
    }

    public AnggaranResponse create(AnggaranRequest request) {
        long total = validate(request);
        SekolahResponse school = mbg2.findSekolah(request.sekolahId())
                .orElseThrow(() -> new NotFoundException("Sekolah tidak ditemukan"));
        var now = OffsetDateTime.now(clock.withZone(TimeConfig.ZONE)).truncatedTo(ChronoUnit.MICROS);
        var budget = new Anggaran(ids.next("ANG", "anggaran_id_seq"), request.sekolahId(), request.startPeriod(),
                request.endPeriod(), total, request.status(), request.description(), now);
        return toResponse(budgets.saveAndFlush(budget), school.nama(), 0L);
    }

    private static long validate(AnggaranRequest request) {
        if (request.endPeriod().isBefore(request.startPeriod())) {
            throw new BadRequestException("Tanggal akhir periode tidak boleh lebih awal dari tanggal awal");
        }
        final long total;
        try {
            total = request.totalAnggaran().longValueExact();
        } catch (ArithmeticException ex) {
            throw new BadRequestException("Total anggaran harus berupa Rupiah bulat dalam rentang yang didukung");
        }
        if (total <= 0) {
            throw new BadRequestException("Total anggaran harus lebih besar dari 0");
        }
        return total;
    }

    private static AnggaranResponse toResponse(Anggaran budget, String schoolName, long totalAllocated) {
        return new AnggaranResponse(budget.getId(), budget.getSekolahId(), schoolName, budget.getStartPeriod(),
                budget.getEndPeriod(), budget.getTotalAnggaran(), budget.getStatus(), budget.getDescription(),
                inJakarta(budget.getCreatedAt()), inJakarta(budget.getUpdatedAt()), totalAllocated,
                Math.subtractExact(budget.getTotalAnggaran(), totalAllocated));
    }

    private static OffsetDateTime inJakarta(OffsetDateTime time) {
        return time.atZoneSameInstant(TimeConfig.ZONE).toOffsetDateTime();
    }
}
