package com.rag.admin.controller;

import com.rag.admin.dto.FeedbackRequest;
import com.rag.admin.entity.AuditLogEntity;
import com.rag.admin.service.AuditService;
import com.rag.admin.service.FeedbackService;
import com.rag.admin.service.MetricsService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Admin endpoints.
 *
 * <ul>
 *   <li>GET  /api/admin/metrics   — HR_ADMIN+</li>
 *   <li>GET  /api/admin/audit     — ADMIN only</li>
 *   <li>GET  /api/admin/dashboard — HR_ADMIN+</li>
 *   <li>POST /api/admin/feedback  — EMPLOYEE+</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class AdminController {

    private final MetricsService metricsService;
    private final AuditService auditService;
    private final FeedbackService feedbackService;

    @GetMapping("/metrics")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> getMetrics() {
        return ResponseEntity.ok(metricsService.getSummary());
    }

    @GetMapping("/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<List<AuditLogEntity>> getAudit(
            @RequestParam(defaultValue = "100") int limit) {
        return ResponseEntity.ok(auditService.getRecentEntries(limit));
    }

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyRole('HR_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, Object>> getDashboard() {
        return ResponseEntity.ok(Map.of(
                "metrics", metricsService.getSummary(),
                "recentAudit", auditService.getRecentEntries(10)
        ));
    }

    @PostMapping("/feedback")
    @PreAuthorize("hasAnyRole('EMPLOYEE', 'HR_ADMIN', 'ADMIN')")
    public ResponseEntity<Map<String, String>> submitFeedback(
            @Valid @RequestBody FeedbackRequest request,
            @AuthenticationPrincipal UserDetails user) {
        feedbackService.recordFeedback(request, user.getUsername());
        return ResponseEntity.ok(Map.of("status", "recorded"));
    }
}
