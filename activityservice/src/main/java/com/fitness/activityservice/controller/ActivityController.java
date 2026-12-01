package com.fitness.activityservice.controller;

import com.fitness.activityservice.dto.ActivityRequest;
import com.fitness.activityservice.dto.ActivityResponse;
import com.fitness.activityservice.dto.AdminActivityStatsResponse;
import com.fitness.activityservice.dto.UserActivitySummaryResponse;
import com.fitness.activityservice.service.ActivityService;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/activities")
@AllArgsConstructor
public class ActivityController {

    private final ActivityService activityService;

    // ─── User Endpoints ─────────────────────────────────────────────────

    @PostMapping
    public ResponseEntity<ActivityResponse> trackActivity(
            @RequestBody ActivityRequest request,
            @RequestHeader("X-User-ID") String userId) {
        request.setUserId(userId);
        return activityService.trackActivity(request);
    }

    @GetMapping
    public ResponseEntity<List<ActivityResponse>> getUserActivities(
            @RequestHeader("X-User-ID") String userId) {
        return ResponseEntity.ok(activityService.getUserActivities(userId));
    }

    @GetMapping("/{activityId}")
    public ResponseEntity<ActivityResponse> getActivity(@PathVariable String activityId) {
        return ResponseEntity.ok(activityService.getActivityById(activityId));
    }

    // ─── Admin Tracking Endpoints ───────────────────────────────────────

    private boolean isAdmin(String role) {
        return "ADMIN".equalsIgnoreCase(role) || "SUPER_ADMIN".equalsIgnoreCase(role);
    }

    /**
     * Admin tracks all activities across all users (with optional filters).
     */
    @GetMapping("/admin/all")
    public ResponseEntity<?> getAllActivitiesForAdmin(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!isAdmin(role)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access denied: Only ADMIN can track all user activities"));
        }
        return ResponseEntity.ok(activityService.getAllActivitiesForAdmin(type, userId));
    }

    /**
     * Admin tracks all activities of a specific user.
     */
    @GetMapping("/admin/users/{userId}")
    public ResponseEntity<?> getUserActivitiesForAdmin(
            @PathVariable String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!isAdmin(role)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access denied: Only ADMIN can track user activities"));
        }
        return ResponseEntity.ok(activityService.getUserActivitiesForAdmin(userId));
    }

    /**
     * Admin tracks platform-wide activity statistics & metrics dashboard.
     */
    @GetMapping("/admin/stats")
    public ResponseEntity<?> getAdminStats(
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!isAdmin(role)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access denied: Only ADMIN can view activity stats"));
        }
        AdminActivityStatsResponse stats = activityService.getAdminActivityStats();
        return ResponseEntity.ok(stats);
    }

    /**
     * Admin tracks activity summaries for all users.
     */
    @GetMapping("/admin/users-summary")
    public ResponseEntity<?> getAllUsersActivitySummaries(
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!isAdmin(role)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access denied: Only ADMIN can view users activity summaries"));
        }
        List<UserActivitySummaryResponse> summaries = activityService.getAllUsersActivitySummaries();
        return ResponseEntity.ok(summaries);
    }

    /**
     * Admin tracks detailed activity summary & metrics for a specific user.
     */
    @GetMapping("/admin/users/{userId}/stats")
    public ResponseEntity<?> getUserActivitySummary(
            @PathVariable String userId,
            @RequestHeader(value = "X-User-Role", required = false) String role) {
        if (!isAdmin(role)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN)
                    .body(Map.of("error", "Access denied: Only ADMIN can view user activity stats"));
        }
        UserActivitySummaryResponse summary = activityService.getUserActivitySummary(userId);
        return ResponseEntity.ok(summary);
    }
}
