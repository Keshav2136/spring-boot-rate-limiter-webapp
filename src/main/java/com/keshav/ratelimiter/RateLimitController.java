package com.keshav.ratelimiter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
public class RateLimitController {
    private final RateLimitService service;
    public RateLimitController(RateLimitService service) { this.service = service; }

    public record CheckRequest(@NotBlank @Size(max = 200) String key,
                               @Min(1) @Max(100000) Integer limit,
                               @Min(1) @Max(86400) Long windowSeconds) {}

    @GetMapping("/healthz")
    public Map<String, Object> health() { return Map.of("status", "ok", "trackedKeys", service.trackedKeys()); }

    @PostMapping("/api/rate-limit/check")
    public ResponseEntity<RateLimitService.Decision> check(@Valid @RequestBody CheckRequest request) {
        RateLimitService.Decision decision = service.check(request.key().trim(), request.limit(), request.windowSeconds());
        HttpStatus status = decision.allowed() ? HttpStatus.OK : HttpStatus.TOO_MANY_REQUESTS;
        return ResponseEntity.status(status)
            .header("X-RateLimit-Limit", String.valueOf(decision.limit()))
            .header("X-RateLimit-Remaining", String.valueOf(decision.remaining()))
            .header("Retry-After", String.valueOf((decision.retryAfterMillis() + 999) / 1000))
            .body(decision);
    }

    @GetMapping("/api/rate-limit/status/{key}")
    public RateLimitService.Decision status(@PathVariable String key) { return service.status(key); }

    @DeleteMapping("/api/rate-limit/{key}")
    public ResponseEntity<Void> reset(@PathVariable String key) {
        return service.reset(key) ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> badRequest(IllegalArgumentException ex) {
        return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
    }
}
