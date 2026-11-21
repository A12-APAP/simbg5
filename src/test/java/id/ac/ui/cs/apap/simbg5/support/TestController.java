package id.ac.ui.cs.apap.simbg5.support;

import id.ac.ui.cs.apap.simbg5.dto.BaseResponseDTO;
import id.ac.ui.cs.apap.simbg5.exception.ConflictException;
import id.ac.ui.cs.apap.simbg5.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.Map;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Test-only endpoints that exercise the scaffolding (security, error mapping) without business code.
 */
@RestController
class TestController {

    record NamedRequest(@NotBlank String nama) {
    }

    @GetMapping("/api/test/me")
    BaseResponseDTO<CurrentUser> me(CurrentUser user) {
        return BaseResponseDTO.ok(user);
    }

    @GetMapping("/api/test/admin")
    @PreAuthorize("hasRole('ADMIN')")
    BaseResponseDTO<String> adminOnly() {
        return BaseResponseDTO.ok("admin");
    }

    @GetMapping("/api/test/conflict")
    BaseResponseDTO<Void> conflict() {
        throw new ConflictException("Data bentrok", Map.of("field", "value"));
    }

    @PostMapping("/api/test/validate")
    BaseResponseDTO<String> validate(@Valid @RequestBody NamedRequest request) {
        return BaseResponseDTO.ok(request.nama());
    }

    @GetMapping("/api/test/param")
    BaseResponseDTO<Integer> param(@RequestParam int value) {
        return BaseResponseDTO.ok(value);
    }

    @GetMapping("/api/test/boom")
    BaseResponseDTO<Void> boom() {
        throw new IllegalStateException("unexpected");
    }

    @GetMapping("/api/internal/test/ping")
    BaseResponseDTO<String> internalPing() {
        return BaseResponseDTO.ok("pong");
    }
}
