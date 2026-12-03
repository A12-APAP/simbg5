# SIMBG5 — Anggaran & Tagihan

**Proyek SIMBG A12 · Fasilkom UI · 3 Desember 2026 (WIB)**
Backend: Spring Boot 4.1.3, Java 21, Gradle, PostgreSQL, Flyway, JPA; port default `8085`. Frontend kelompok: Vue 3 + TypeScript, melalui API Gateway dan layanan autentikasi Profile.

> **Status dokumen.** Ini adalah laporan implementasi dan Quality Assurance **SIMBG5**, bukan sertifikasi seluruh SIMBG A12. Hasil uji lokal dan hasil deploy dibedakan. Angka dari checkpoint lama tidak disajikan sebagai hasil versi CRUD terbaru. Pada pemeriksaan terakhir, frontend sudah ter-deploy, tetapi halaman `/mbg5/denda` masih menampilkan `Resource tidak ditemukan`; backend CRUD terbaru belum terbukti aktif di target publik. Masalah tersebut **terbuka** sampai versi backend, routing Gateway dan response API diverifikasi.

## Daftar isi

1. [Cakupan dan arsitektur](#1-cakupan-dan-arsitektur)
2. [Menjalankan aplikasi dan pengujian](#2-menjalankan-aplikasi-dan-pengujian)
3. [Ringkasan quality assurance](#3-ringkasan-quality-assurance)
4. [TDD, regression test, dan coverage](#4-tdd-regression-test-dan-coverage)
5. [Load testing](#5-load-testing)
6. [Stress testing](#6-stress-testing)
7. [Profiling JFR](#7-profiling-jfr)
8. [Security testing](#8-security-testing)
9. [Monitoring platform](#9-monitoring-platform)
10. [CI/CD, strategi deployment, rollback](#10-cicd-strategi-deployment-dan-rollback)
11. [Matriks rubrik dan batas pembuktian](#11-matriks-rubrik-dan-batas-pembuktian)
12. [Konvensi dan referensi](#12-konvensi-dan-referensi)

## 1. Cakupan dan arsitektur

SIMBG5 mengelola **Anggaran, Komponen Anggaran, Klaim, ClaimItem, Invoice/Tagihan, pembayaran, dan Denda Insiden**. SIMBG5 bertanggung jawab atas database domain keuangannya, bukan database microservice lain. Arsitektur aplikasi mengikuti `Controller → Service → Repository`, dengan DTO di API dan validasi/otorisasi di backend. Identitas pengguna berasal dari JWT (`sub`), komunikasi internal menggunakan `RemoteServiceCaller`, `X-API-KEY`, `X-Request-Id`, timeout dan circuit breaker pada integrasi yang tersedia. Respons API bisnis mengikuti envelope `BaseResponseDTO` (`status`, `message`, `timestamp`, `data`).

| Sistem | Data / tanggung jawab | Penggunaan oleh SIMBG5 |
|---|---|---|
| Profile + Gateway | Akun, autentikasi JWT, routing publik | Login, identity/role, request API pengguna |
| MBG1 | Katalog/master bahan baku | Validasi referensi bahan dan tarif bila dibutuhkan |
| MBG2 | Sekolah, operator, **LaporanInsiden** | Referensi sekolah, scope operator, laporan sumber denda |
| MBG3 | Pemetaan sekolah–dapur | Scope dapur untuk aturan keuangan terkait |
| MBG4 | Purchase Order dan penerimaan barang | Referensi pengadaan; PO eligible `SELESAI`/`DITUTUP`, nilai barang diterima |
| **SIMBG5** | Anggaran, Claim, Invoice, **DendaInsiden** | Persistence domain sendiri; tidak mengakses DB service lain |

**Denda Insiden:** laporan sumber tetap berada di MBG2, sedangkan record denda berada di PostgreSQL SIMBG5. Endpoint `GET /api/denda` dan `GET /api/denda/{id}` membaca denda lokal; `/api/denda/insiden` serta detail laporan membaca MBG2. UI `Laporan Insiden` dan `Denda Insiden` terpisah. Hanya `ADMIN` dan `KOORDINATOR_BGN` yang boleh membuat, mengubah, atau membatalkan denda; `OPERATOR_SEKOLAH` hanya membaca sekolah yang berada dalam scope JWT-nya. Record denda berstatus `DITETAPKAN` dapat diubah/dibatalkan, kemudian menjadi `DIBATALKAN` (terminal, tidak hard-delete). Satu laporan hanya dapat memiliki satu denda, termasuk setelah pembatalan. Nominal Rp integer positif dan alasan wajib; pembatalan mencatat alasan, aktor, dan waktu. Input Create hanya menerima laporan MBG2 berstatus `SELESAI` berdasarkan **keputusan implementasi proyek terbaru**, bukan daftar status resmi yang lengkap dari backlog. Jenis denda berupa teks nonblank, dan ID denda dihasilkan dari sequence dengan prefix `DND` menurut keputusan implementasi yang sama.

**Konflik spesifikasi yang didokumentasikan:** narasi lama menempatkan denda di MBG2, tetapi backlog/EERD dan keputusan terbaru menempatkan persistence denda di SIMBG5. Implementasi ini mengikuti keputusan terbaru; ketidaksesuaian dokumen tidak disembunyikan. Validasi lintas layanan tidak berarti data laporan disalin menjadi tabel baru.

## 2. Menjalankan aplikasi dan pengujian

Dari repository `infra`, siapkan PostgreSQL untuk SIMBG5 (Compose default `simbg5-db:5432`, port host `5445`, nama DB `simbg5_db`). Sesuaikan konfigurasi `.env` dengan `.env.example`, termasuk `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET` (minimal 32 karakter), `API_KEY`, serta URL dependency yang benar. Jangan commit `.env` atau rahasia. Gateway, Profile dan MBG2 diperlukan untuk alur Denda Insiden yang diautentikasi; MBG1/MBG3/MBG4 dibutuhkan untuk alur bisnis yang memakai referensi masing-masing.

```bash
# Dari repo infra
docker compose up -d simbg5-db

# Dari repo simbg5
cp .env.example .env
./gradlew bootRun
curl -fsS http://localhost:8085/actuator/health
```

```powershell
# Windows, dari repo simbg5
Copy-Item .env.example .env
.\gradlew.bat bootRun
Invoke-RestMethod http://localhost:8085/actuator/health
```

```bash
./gradlew test
./gradlew integrationTest  # Docker / Testcontainers
./gradlew checkstyleMain checkstyleTest checkstyleTestFixtures checkstyleIntegrationTest
./gradlew jacocoTestReport jacocoTestCoverageVerification
./gradlew check assemble
```

**Keamanan uji:** untuk E2E, load, stress dan OWASP ZAP Active Scan, gunakan PostgreSQL dan akun sintetis **disposable**. Jangan jalankan serangan aktif atau seeding ke deployment kelompok/production. Flyway `V7__create_denda_insiden.sql` menambah persistence denda; `V8__add_denda_cancellation.sql` menambah audit pembatalan. Migrasi ke database non-disposable harus menunggu backup dan persetujuan checksum.

## 3. Ringkasan quality assurance

Berikut angka yang tersedia pada **3 Desember 2026**. Pengujian performa, ZAP, JFR, dan monitoring lokal mengacu baseline QA **`ec53f4c`**, bukan binary CRUD terbaru. Pengujian CRUD terpisah telah dijalankan pada workspace kerja lokal dan dilaporkan selesai; deployment produksi belum tervalidasi.

| Mekanisme | Hasil terukur | Bukti dan batasan |
|---|---|---|
| Unit/MVC backend versi CRUD | **173/173** PASS (laporan regresi lokal terakhir) | Unit, otorisasi, validasi. CI pasca patch MR masih terhambat runner pada pengamatan terakhir |
| PostgreSQL integration versi CRUD | **46/46** PASS pada Testcontainers | Migrasi V7/V8, data lokal, duplikasi dan konkurensi diuji |
| Frontend unit | **435/435** Vitest PASS, type-check/build/lint PASS | Laporan eksekusi lokal setelah CRUD |
| Browser E2E lokal | **7/7** kelompok skenario PASS | Gateway + Profile + MBG2 lokal/disposable, **bukan** production browser |
| Coverage gabungan backend CRUD | **1.451/1.457 line (99,59%)**, **349/400 branch (87,25%)** | Laporan terbaru lokal; enam baris yang tidak tercakup ada di konfigurasi monitoring; bukan coverage seluruh kelompok |
| Load testing | **1.000** request, 0 error, p95 **79 ms** | JMeter 12 virtual users pada baseline QA; [dashboard](load-test/evidence/load-dashboard.png) |
| Stress testing | **13.758** request, 0 error, p95 keseluruhan **321 ms** | Sampai 60 virtual users; [dashboard](load-test/evidence/stress-dashboard.png) |
| Security (Active Scan) | **0 High, 0 Medium, 0 Low; 651 Informational** | ZAP Active lokal, scope 43 URL OpenAPI; DOM XSS browser scan **belum berhasil diverifikasi**; JSON (arsip QA lokal) |
| Profiling | JFR **61 detik**, 55 execution samples, 5 GC events | [metrik](load-test/evidence/jfr-metrics.json) |
| Monitoring | **8 panel** dan `up=1` dalam stack disposable | Grafana lokal terukur; scrape/panel production SIMBG5 **belum diverifikasi** |

**Status CI/CD per 3 Desember 2026.** MR !10 sudah masuk `main` di `0397c8ec`. Pipeline #306525 mencatat 219 tes dan berhasil memublikasikan image. Job production gagal. Backend publik masih memakai `local/simbg5:addd66c` melalui Nginx dan Compose. Frontend telah dideploy dan daftar denda dilaporkan menampilkan `Resource tidak ditemukan`.

## 4. TDD, regression test, dan coverage

**Baseline QA sebelum CRUD** (`ec53f4c`): 160 unit/MVC dan 42 integration test lulus; JaCoCo unit 1.189/1.326 baris (**89,67%**), 287/350 branch (**82,00%**); gabungan unit+integration 1.326/1.326 line (**100%**), 309/350 branch (**88,29%**). Scope JaCoCo mengecualikan kelas bootstrap `*Application`. Bukti baseline: [unit](load-test/evidence/unit-coverage.png), [gabungan](load-test/evidence/combined-coverage.png), [JSON provenance](load-test/evidence/coverage-and-test.json). Angka baseline tersebut **bukan** coverage source CRUD final.

**Checkpoint setelah CRUD**: 173 unit/MVC + 46 PostgreSQL integration test, dengan cakupan gabungan **99,59% line / 87,25% branch** menurut laporan pengujian lokal Codex. Backend Checkstyle, JaCoCo gate 80%, dan assemble dilaporkan PASS; frontend 435/435 Vitest, type-check, lint dan build juga PASS. Test mencakup role Create/Update/Cancel, nominal integer eksak, status laporan eligible, ID unik, duplicate penalty (termasuk concurrent: satu `201` dan satu `409`), school scoping, audit pembatalan, outage MBG2 (`503` tanpa insert tambahan), dan immutable setelah Cancel. Integration PostgreSQL memakai database disposable; penggunaan mock pada kasus tertentu dibedakan dari panggilan provider nyata.

**TDD:** keberadaan test dan coverage tinggi **tidak otomatis membuktikan siklus TDD**. Contoh yang tercatat adalah tes regresi parser Rupiah yang **gagal sebelum perbaikan** pada kasus nominal besar dan lulus sesudah perbaikan (`money.ts` dan tes frontend). Ini membuktikan RED→GREEN untuk perbaikan tersebut; tahap REFACTOR independen belum terbukti. Regresi kontrak header memakai test deterministik `MockRestServiceServer` setelah test berbasis loopback timeout di CI; tidak ada klaim bahwa semua fitur dikembangkan test-first. Untuk rubrik TDD, reviewer dapat memakai diff, output test sebelum/sesudah, dan riwayat commit yang betul-betul ada; jangan menyamakan hasil uji setelah implementasi dengan bukti TDD historis.

**Perintah reproduksi:** `./gradlew check assemble` dan `./gradlew integrationTest` (Docker aktif). Untuk reproduksi coverage gabungan baseline, gunakan skrip `load-test/combined-coverage.gradle` dari arsip QA lokal bersama execution data yang sesuai; jangan memakai screenshot lama untuk mengklaim persentase versi terbaru. Frontend dites di repository terpisah (`npm ci`, `npm run build`, `npx vitest run`, sesuai scripts repo).

## 5. Load testing

**Lingkungan:** baseline QA `ec53f4c`, laptop Windows 11 (Ryzen 5 4600H, RAM 15,4 GiB, JDK 21.0.8), PostgreSQL disposable. Semua komponen, Gateway, dan JMeter berbagi satu mesin. Dataset kecil: dua sekolah, lima Anggaran, lima komponen, sepuluh Claim/ClaimItem, tiga Invoice dan tiga pembayaran. Latensi tidak dapat diekstrapolasi menjadi kapasitas AWS. [Konfigurasi](load-test/evidence/setup.json) · Panduan reproduksi (arsip QA lokal).

Satu siklus tiap thread berisi sembilan GET. Health diakses langsung. Dashboard, daftar sekolah, Anggaran, komponen, Claim, Invoice, dan statistik diakses melalui Gateway dengan JWT ADMIN sintetis. Daftar Anggaran internal diakses langsung pada service lokal dengan API key uji. Semua sampler mengasersi status 200. **12 pengguna** naik selama 10 detik dan bertahan 30 detik, dengan think time acak **250–500 ms** per request.

| Sampel | Error | Rata-rata | Median | p95 | p99 | Maksimum | Throughput |
|-------:|------:|----------:|-------:|----:|----:|---------:|-----------:|
| 1.000 | 0 (0,00%) | 41,83 ms | 38 ms | 79 ms | 108 ms | 187 ms | 25,36 req/s |

Endpoint terlama adalah dashboard dengan rata-rata 66,21 ms dan p95 103 ms. Daftar Anggaran menyusul pada 62,06 ms dan p95 100 ms. Dashboard memanggil MBG2 dan mengagregasi Anggaran serta Invoice dalam backend. Daftar Anggaran meminta nama sekolah dari MBG2 dan membuat DTO setiap Anggaran. Angka request mencakup biaya Gateway serta service dan belum memisahkan waktu jaringan provider, database, dan serialisasi. [Metrik per endpoint](load-test/evidence/performance.json) · Sampel CSV dan rencana JMeter (arsip QA lokal)

Benchmark Node.js sebelumnya mencatat 680 GET dashboard tanpa error. Run tersebut memakai skenario dashboard saja dan tidak digabung dengan angka JMeter di atas. [Verifikasi historis](load-test/evidence/historical-qa.json)

![Dashboard load test SIMBG5 dari sampel JMeter](load-test/evidence/load-dashboard.png)
![p95 load test menurut waktu](load-test/evidence/load-over-time.png)

## 6. Stress testing

Empat tahap JMeter berurutan pada stack disposable yang sama. Tiap tahap menaikkan thread selama 6 detik dan mempertahankan beban 18 detik. Think time 50–100 ms per sampler. Durasi metrik per tahap diukur dari awal sampel pertama sampai akhir sampel terakhir. Throughput total memakai jumlah durasi tahap dan mengecualikan jeda menjalankan JMeter di antaranya. Persentil memakai nearest-rank dari seluruh sampel relevan.

| Tahap | Pengguna | Throughput | Rata-rata | p95 | p99 | Maksimum | Error |
|------:|---------:|-----------:|----------:|----:|----:|---------:|------:|
| 1 | 12 | 89,00 req/s | 43,39 ms | 76 ms | 101 ms | 147 ms | 0 |
| 2 | 24 | 137,62 req/s | 76,92 ms | 146 ms | 204 ms | 442 ms | 0 |
| 3 | 40 | 165,89 req/s | 134,96 ms | 257 ms | 337 ms | 525 ms | 0 |
| 4 | 60 | 182,29 req/s | 211,62 ms | 408 ms | 523 ms | 752 ms | 0 |

Total **13.758 sampel**, 0 error, rata-rata 131,41 ms, median 109 ms, p95 321 ms, p99 446 ms, dan throughput 143,81 req/s. Indikasi mulai jenuh terlihat pada **40→60 pengguna**. Penambahan pengguna 50% menaikkan throughput hanya 9,9%, sedangkan p95 naik 58,8%. Throughput masih bertambah pada tahap terakhir, sehingga titik jenuh penuh dan kapasitas berkelanjutan belum terukur. Keempat tahap menerima status yang diharapkan. Tidak ditemukan defect HTTP pada run ini.

Pada stress, daftar Anggaran paling lambat pada rata-rata 198,46 ms (p95 441 ms), diikuti dashboard pada 184,00 ms (p95 366 ms). Statistik, daftar Invoice, dan Claim rata-rata 134,73 ms, 132,86 ms, dan 128,54 ms. Profiling lebih panjang dengan fixture besar dan pengukuran SQL terpisah diperlukan untuk menilai biaya agregasi, antrian thread, waktu provider, dan ukuran respons. [Data tiap tahap](load-test/evidence/performance.json)

![Dashboard stress test SIMBG5 dari sampel JMeter](load-test/evidence/stress-dashboard.png)
![p95 per tahap stress](load-test/evidence/stress-over-time.png)

## 7. Profiling JFR

JFR `settings=profile` merekam proses SIMBG5 selama **61 detik**, termasuk startup JMeter dan run load. Event properti sistem dan environment awal dinonaktifkan. Bukti menyimpan ringkasan dan metrik yang dipilih. Angka metode menghitung frame aplikasi pertama yang terlihat pada tiap execution sample.

| Aspek | Temuan |
|-------|--------|
| GC | 4 event G1 Young dan 1 event G1 Old. Total pause 98,74 ms, pause event terbesar 56,91 ms. |
| CPU | 55 sampel CPU proses. Rata-rata 4,68% dan maksimum 13,86% menurut event JFR. |
| Heap | Heap sebelum GC maksimum 113,22 MiB. Heap sesudah GC 56,16–62,75 MiB. Jendela singkat ini tidak cukup untuk menyimpulkan ada atau tidaknya memory leak. |
| Method terpanas (kode aplikasi) | `RequestIdFilter.doFilterInternal` muncul pada 9 sampel; `PaymentInvoiceServiceImpl.getDashboardTotals` pada 3; `BudgetServiceImpl.getTotalBudgetAmount` dan akses `RemoteMbg2Client` masing-masing pada 2. Frame filter mencakup waktu kerja request di bawahnya. |
| Frame library | Sampel tersebar. Contoh mencakup Tomcat NIO, pembacaan socket JDK, observability Spring HTTP, dan operasi koleksi. Tidak terlihat satu frame library yang dominan. |
| Alokasi | 2.124 `ObjectAllocationSample`. Bobot sampel terbesar `byte[]` sekitar 80,43 MiB, diikuti `LocalTime` 30,82 MiB dan `ArrayList` 23,89 MiB. Bobot JFR mengestimasi tekanan alokasi dan berbeda dari heap yang menetap. |

Hasil mendukung jalur school lookup dan agregasi finansial sebagai sasaran pengukuran lanjutan. Saat ini dashboard memuat data Anggaran dan Invoice untuk menjumlahkan nilainya di Java. Bandingkan query agregasi atau proyeksi terbatas dengan implementasi saat ini menggunakan fixture lebih besar dan pengujian scope yang sama sebelum mengubah kontrak. Data ini tidak menetapkan database atau serialisasi sebagai penyebab tunggal. [JFR summary](load-test/evidence/jfr-summary.txt) · [Metrik JFR](load-test/evidence/jfr-metrics.json)

## 8. Security testing

**Lingkungan lokal disposable.** Baseline OWASP ZAP **passive** pada Swagger UI menemukan CSP Header Not Set (Medium) dan Modern Web Application (Informational). Recheck setelah CSP terfokus pada Swagger/OpenAPI/health menunjukkan 0 High/Medium/Low, satu Informational; browser merender Swagger tanpa pelanggaran CSP pada scope tersebut. Perbaikan ini bukan bukti bahwa semua halaman publik bebas CSP issue. [Baseline passive](load-test/evidence/zap-report.png) · [CSP recheck](load-test/evidence/zap-csp-recheck.png) · [Konfigurasi](load-test/evidence/security-regression.json).

**OWASP ZAP 2.17.1 Active Scan** dijalankan kemudian pada API SIMBG5 loopback yang diautentikasi (import OpenAPI publik: 43 URL), mencapai 100% dan mencatat **25.171 HTTP messages**. Laporan hasil: **0 High, 0 Medium, 0 Low, 651 Informational** (624 `User Agent Fuzzer`, 27 `Information Disclosure - Sensitive Information in URL`). Alert informasional tidak boleh disebut otomatis false positive; periksa konteks request terkait dan jangan pernah menampilkan token/rahasia dalam URL. ZAP Active JSON (arsip QA lokal) · HTML (arsip QA lokal) · screenshot (arsip QA lokal).

**Keterbatasan:** browser rule **DOM-based XSS** sempat gagal dieksekusi karena WebDriver; Firefox/GeckoDriver berhasil diluncurkan pada smoke test berikutnya, tetapi **tidak ada bukti hasil rule DOM XSS yang lengkap**. Active Scan pada JSON API dan 0 temuan tidak membuktikan semua halaman frontend bebas DOM XSS. Security regresi tambahan meliputi JWT, API key pada internal path, role, scope objek, input invalid, dan fallback provider. Semua Active Scan memerlukan database disposable karena dapat mengirim request mutasi. Tidak ada pengujian agresif pada production.

## 9. Monitoring platform

**Lokal yang telah dibuktikan:** Spring Actuator + Micrometer Prometheus, Prometheus **3.5.0**, Grafana **12.4.0**. Profile monitoring dengan kunci khusus membatasi `/actuator/prometheus`; request anonim atau token yang salah ditolak. Scrape 3 detik dari service `simbg5:8085` dan delapan panel menunjukkan health/up, request rate, HTTP 5xx, p95, heap JVM, CPU, thread dan GC. Snapshot lokal mencatat `up=1`, HTTP ~1,68 req/s, 5xx ~0,55 req/s (15 respons 503 sengaja dipicu ketika provider fixture offline), p95 ~100,38 ms, heap 64,78 MiB, 28 thread dan GC pause total 22 ms. [Dashboard](load-test/evidence/grafana-simbg5-local-disposable.png) · [Metrik](load-test/evidence/monitoring-local.json) · Reproduksi (arsip QA lokal).

**Deployment server:** sebelum rilis CRUD, observasi read-only EC2 mencatat health/readiness/liveness HTTP 200 dan Prometheus anonim 401; scraper Prometheus dan Grafana pada host SIMBG5 tidak aktif. Screenshot delapan panel SIMBG5 **di server deployment belum terbukti**, walau Grafana lokal dan bukti Prometheus di luar host mungkin tersedia. [Observasi tertanggal](load-test/evidence/monitoring-production-readonly.json). Screenshot lokal **jangan** diberi label production. Setelah rilis valid, verifikasi target metric scrape sebenarnya, `up`, rentang waktu, image SHA dan database yang dipantau.

## 10. CI/CD, strategi deployment, dan rollback

### Pipeline GitLab → Docker Hub → K3s

Konfigurasi repository menggunakan `verify → integration → package → publish-image → deploy` pada GitLab CI. `verify` menjalankan Checkstyle, JUnit dan JaCoCo gate 80% line; `integration` menjalankan PostgreSQL Testcontainers dengan Docker-in-Docker; `package` membuat Boot JAR. Pada branch yang diizinkan, `publish-image` membangun Docker image `dracoengine/simbg5:<full-commit-sha>`, push ke Docker Hub, lalu merekam **immutable image digest** `@sha256:...` dan **checksum seluruh input Flyway** di artifact `release.env`. Job deployment memakai SSH dengan pinned known hosts dan memanggil release script yang terinstal di EC2. Kunci SSH, token registry, dan nilai rahasia disimpan sebagai variabel GitLab/Secret; tidak ditulis di README.

```text
Merge Request / branch integration
          |
          v
   verify (Checkstyle + JUnit + JaCoCo ≥80%)
          |
   integration (Testcontainers/PostgreSQL)
          |
      package (Boot JAR)
          |
 publish-image (commit SHA + Docker digest + migration SHA)
          |
          +-- dev --> deploy-k3s-staging (jika staging enabled)
          |
          +-- main --> deploy-k3s production [MANUAL]
                         |
                    SSH release guard
                         |
                   rollout + smoke
                         |
                    success / rollback
```

### Strategi CD yang benar-benar diimplementasikan

**Strategi runtime utama: Kubernetes `Recreate` (satu replika), dengan staged verification, controlled cutover, smoke test, dan rollback berbasis image sebelumnya.** File `deploy/k3s/deployment.yaml` menggunakan `strategy.type: Recreate`, `replicas: 0` sebagai manifest awal, startup/readiness/liveness probes dan `revisionHistoryLimit: 3`. Saat diaktifkan, satu replica K3s diperbarui melalui `kubectl set image` dan diverifikasi menggunakan `kubectl rollout status`. Strategi ini **bukan** rolling update maupun zero-downtime blue-green berkelanjutan; karena `Recreate`, ada kemungkinan jeda layanan saat penggantian pod.

**Cutover pertama memiliki karakteristik *blue-green-like* yang terbatas**: aplikasi Compose lama tetap menjadi jalur publik sementara kandidat K3s diuji lewat internal Traefik dan loopback HTTPS preview `:8443`. Cutover manual mem-backup konfigurasi Nginx, menghentikan app lama sebelum menyalakan Flyway di K3s, mengubah proxy Nginx ke Traefik setelah smoke, dan memeriksa PostgreSQL Compose tetap hidup. Jika kritis gagal, mekanisme cutover berusaha mengembalikan Nginx serta Compose. Ini **bukan** implementasi blue-green penuh untuk setiap rilis: ada fase berhenti/beralih, satu namespace production, dan dependency database bersama. Jangan klaim zero downtime.

**Rilis setelah cutover** memakai immutable digest yang sudah disetujui, `Recreate` 1 replica, readiness dan smoke check. Remote `release.sh` memeriksa marker `production-enabled`, kecocokan `approved-migrations.sha256`, memastikan Compose tidak lagi menjadi pemilik app, mengambil image sebelumnya, lalu melakukan rollout. Jika rollout/smoke gagal, script mengembalikan image sebelumnya dan men-test ulang. **Rollback image tidak otomatis membatalkan migrasi Flyway atau state database**; perubahan V7/V8 wajib review backup, kompatibilitas skema dan approval checksum sebelum deploy. DB selalu diperlakukan sebagai data penting yang dipertahankan.

**Staging bukan salinan environment production yang sepenuhnya independen** pada desain yang diperiksa: script staging mengharuskan Compose masih aktif dan menolak operasi setelah marker production-enabled muncul. Sesudah cutover, staging perlu namespace/database/server terpisah atau job staging dinonaktifkan (`SIMBG5_STAGING_ENABLED=false`). Status isolasi aktual harus diverifikasi sebelum merge/push ke `dev`, karena deploy staging pada branch tersebut bisa otomatis berjalan. Dokumentasi prosedur terperinci: [deploy/README.md](deploy/README.md) dan `deploy/k3s/{stage,stage-release,preview-nginx,cutover,release,smoke}.sh`.

### Bukti deployment dan kendala yang masih terbuka

| Pemeriksaan | Bukti terakhir yang diketahui | Kesimpulan |
|---|---|---|
| `main` backend `55f72c4` | Pipeline #306435: 219 test tercatat; **deploy-k3s gagal** | Merge source bukan bukti image CRUD telah aktif |
| Test smoke publik | `/actuator/health=200`, API anonim `/api/denda/insiden=401`, `/api/internal/anggaran=403` via Nginx | Edge API internal terblokir; **404-only** pada smoke sebelumnya tidak cocok dengan 403 |
| Perbaikan smoke | Commit `898f9ed` MR !10 mengizinkan `403/404` pada probe internal | Patch terarah sudah diuji lokal, status rollout akhir belum terbukti |
| Stabilitas test client | Commit `1cb29c6` mengganti tes header loopback 500 ms dengan `MockRestServiceServer` | 173/173 lokal; CI MR sempat gagal runner/system failure tanpa test, bukan bukti code fail |
| Frontend publik | Deployment FE dilaporkan berhasil | Pada `/mbg5/denda` masih muncul `Resource tidak ditemukan` dan tombol Tambah disabled. Backend/routing mesti diperiksa |
| Monitoring production | Scrape Grafana/Prometheus SIMBG5 belum terbukti | Jangan menyalin screenshot dashboard lokal sebagai production |

**Blocker production #306525.** Jurnal sudo mencatat tiga eksekusi release untuk image `0397c8ec` dengan digest Docker Hub `sha256:9a1c93a3b418ad8e8bdecc3214774c5017ab68d74c146188cf70e9d4ddf472c6` dan checksum Flyway `5172ae46480dc759a7fcf36d48e8c4b15eb259c993e131e5233f0c26d1a3fac9`. Kedua file state cutover belum ada. Release terpasang mengembalikan exit 1 tanpa pesan pada guard ini. Pod lama `d8803db` mengalami `CrashLoopBackOff` dan log mencatat penolakan koneksi database. EndpointSlice PostgreSQL menunjuk IP Docker lama. Ikuti [runbook cutover sesuai vhost aktual](deploy/README.md#production-still-served-by-compose).

### Verifikasi setelah rilis dan pemulihan

1. Periksa GitLab job `verify`, `integration`, `package`, `publish-image` serta metadata `IMAGE_REF` (SHA/digest), tanpa mengekspos secret.
2. Verifikasi backup dan persetujuan checksum V7/V8, isolasi staging-production, marker production, serta remote release script terinstal cocok dengan yang direview.
3. Selesaikan cutover pertama sebelum menjalankan job manual `deploy-k3s` untuk rilis berikutnya; periksa rollout readiness, `/actuator/health` dan status 401/403/404 sesuai policy Nginx.
4. Melalui Gateway + akun pengujian yang sah, verifikasi daftar/detail denda, Create/Update/Cancel dan data MBG2 `SELESAI` pada DB yang tepat. Verifikasi frontend dan backend memakai versi yang kompatibel. Jangan membuat record demo pada data produksi riil tanpa izin.
5. Pantau error rate, response time, database, pod restarts dan log. Jika gagal, rollback image sesuai release script dan validasi data; untuk Flyway jangan melakukan rollback SQL otomatis yang belum diuji.

## 11. Matriks rubrik dan batas pembuktian

Rubrik kelompok memiliki bobot **Design 30%, Quality Assurance 10%, Architecture 30%, Deployment 20%, Peer Review 10%**. Bagian Level 4 yang tersedia berasal dari screenshot rubrik terpotong; tabel ini **bukan perhitungan skor** dan tidak mengarang kriteria yang tidak terlihat.

| Dimensi rubrik | Bobot | Bukti SIMBG5 yang tersedia | Gap untuk level maksimal / tindak lanjut |
|---|---:|---|---|
| Design | 30% | Layering, DTO, Dependency Injection, batas transaksi, keamanan per role, idempotensi/constraint pada denda, pola client antarlayanan | Buktikan **manfaat terukur** prinsip desain dari artefak/diff/perbandingan nyata; tidak mengklaim improvement tanpa pengukuran |
| QA | 10% | JUnit+Testcontainers+JaCoCo gate 80%, FE Vitest, JMeter load/stress, ZAP Active/Passive, JFR, Grafana lokal | Dokumentasi TDD penuh RED–GREEN–REFACTOR belum lengkap; DOM XSS browser belum terbukti; platform monitoring **di deployed server** dan coverage **seluruh kelompok** harus diverifikasi bersama |
| Architecture | 30% | SIMBG5 REST/DB owner, JWT & scope, Profile/Gateway+MBG2 E2E lokal, PO MBG4 lokal asli `SELESAI`/`DITUTUP` dan nilai penerimaan `2,5 × Rp100 = Rp250` | Integrasi live seluruh lima modul, Profile, Gateway dan kebijakan auth antarlayanan tidak boleh disimpulkan dari satu service |
| Deployment | 20% | CI/CD lima tahap, image pinned digest, checksum migration, K3s probes, `Recreate`, preview/cutover/rollback scripts, frontend deployed | Backend CRUD production belum terverifikasi, job deploy gagal; semua modul live, isolasi staging dan rollback/migrasi perlu bukti riil |
| Peer Review | 10% | Riwayat commit, MR dan ringkasan kontribusi siap digunakan sebagai bahan | Penilaian rekan adalah keputusan tim; tidak ada skor yang boleh ditulis tanpa penilaian nyata |

**Catatan penting:** line coverage unit SIMBG5 >80% bukan bukti seluruh grup >80%; data monitoring lokal bukan bukti Grafana production. Status service upstream sengaja offline saat pengujian tertentu juga tidak dengan sendirinya berarti source code salah. Reviewer harus melihat environment, tanggal dan scope setiap hasil.

## 12. Konvensi dan referensi

- Development: branch fitur/MR ke `dev` untuk integrasi, `main` untuk release. Jangan merge tanpa memastikan job auto-deploy `dev` tidak menargetkan DB production. Gunakan Conventional Commits.
- Code style: baris maksimal 120 karakter; pisahkan DTO dari entity; constructor injection; role dan scope wajib diperiksa backend.
- DB: setiap service memiliki domain persisten sendiri. Perubahan skema versi baru menggunakan Flyway, tidak memodifikasi migration terpasang. Tidak ada foreign key antardatabase microservice.
- Catatan replikasi: load-test/README.md (arsip QA lokal) (QA), [deploy/README.md](deploy/README.md) (CD), file konfigurasi `.gitlab-ci.yml`, `deploy/ci/`, dan `deploy/k3s/`.
- Bukti baseline lokal berada di `load-test/evidence/`. Bukti terbaru implementasi DendaInsiden disimpan pada folder handoff kerja `final-evidence/denda-crud/` milik pengembang; **folder lokal itu tidak otomatis tersedia di repository GitLab**. Jika bukti tersebut tidak disertakan, tandai angka CRUD sebagai laporan tes lokal dan reproduksi kembali untuk review.
- Jangan mengunggah `.env`, token, API key, backup database, cache Git, atau artefak yang memuat credential. Screenshots/data QA dari stack disposable tidak boleh mengandung identitas orang nyata.


Snapshot QA yang terhubung disertakan di repo. Laporan mentah OWASP ZAP Active, sampel mentah JMeter dan harness reproduksi lengkap hanya tersedia di arsip QA lokal.
