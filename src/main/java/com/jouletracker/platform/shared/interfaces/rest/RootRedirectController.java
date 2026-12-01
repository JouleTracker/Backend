package com.jouletracker.platform.shared.interfaces.rest;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.jspecify.annotations.NullMarked;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.view.RedirectView;

import java.util.Map;

/**
 * Lightweight web controller redirecting the application root to Swagger UI
 * and exposing a public health-check endpoint for Render deployment probes.
 */
@RestController
@Tag(name = "Health", description = "Public service availability probe")
@NullMarked
public class RootRedirectController {

    /**
     * Redirects root path requests ({@code GET /}) to Swagger UI.
     *
     * @return HTTP 302 Found redirect to {@code /swagger-ui.html}
     */
    @Hidden
    @GetMapping("/")
    public RedirectView redirectToSwaggerUi() {
        var redirectView = new RedirectView("/swagger-ui.html");
        redirectView.setStatusCode(HttpStatus.FOUND);
        return redirectView;
    }

    /**
     * Exposes a lightweight public health check endpoint for Render probes.
     *
     * @return HTTP 200 OK with {@code {"status":"UP"}}
     */
    @GetMapping(value = "/health", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "Health check", description = "Returns service availability status for deployment health checks.")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Map.of("status", "UP"));
    }
}
