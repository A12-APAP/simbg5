# simbg5

SIMBG5 - Anggaran dan Tagihan. Spring Boot 4.1, Java 21, port **8085**.

See the `infra` repository for the whole system (databases, ports, running everything together).

## Run

1. Start its database (from the `infra` repository: `docker compose up -d`; Profile's database with
   `docker compose --profile profile up -d`). It listens on `localhost:5445`, database `simbg5_db`.
2. Copy the environment template and fill in `JWT_SECRET` (at least 32 characters) and `API_KEY`, the same values as every service:

   ```bash
   cp .env.example .env
   ```

3. Start it:

   ```bash
   ./gradlew bootRun
   ```

   On Windows use `gradlew.bat bootRun`. Check it with `curl http://localhost:8085/actuator/health`.

## Test

```bash
./gradlew test
```

```bash
./gradlew build
```

- `test`: unit and slice tests (JUnit 5, Mockito, Spring Security Test).
- `integrationTest`: boots the service against a throwaway PostgreSQL via Testcontainers (needs Docker).
- `build`: Checkstyle, unit tests, the 80% line-coverage gate (JaCoCo), integration tests and
  `build/libs/simbg5.jar`. Coverage report: `build/reports/jacoco/test/html/index.html`.

## Conventions

- Every response, errors included, is `{ status, message, timestamp, data }`; `status` equals the HTTP status.
- Lines ≤ 120 characters, files ≤ 300 lines (Checkstyle fails the build otherwise).
- Branches: `main` (releases), `dev` (integration), work on `feat/…`, `fix/…`, `chore/…` branches merged into
  `dev` through merge requests. Conventional Commits, e.g. `feat(simbg5): …`.
