package com.fitness.activityservice.service;

import com.fitness.activityservice.dto.ActivityRequest;
import com.fitness.activityservice.dto.ActivityResponse;
import com.fitness.activityservice.dto.AdminActivityStatsResponse;
import com.fitness.activityservice.dto.UserActivitySummaryResponse;
import com.fitness.activityservice.enums.ActivityType;
import com.fitness.activityservice.model.Activity;
import com.fitness.activityservice.repository.ActivityRepo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ActivityService {

    public final ActivityRepo activityRepo;
    public final UserValidationService userValidationService;
    private final KafkaTemplate<String, Activity> kafkaTemplate;

    public ActivityService(ActivityRepo activityRepo,
                           UserValidationService userValidationService,
                           KafkaTemplate<String, Activity> kafkaTemplate) {
        this.activityRepo = activityRepo;
        this.userValidationService = userValidationService;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Value("${kafka.topic.name}")
    private String topicName;

    // ─── User Self-Tracking Methods ─────────────────────────────────────

    public ResponseEntity<ActivityResponse> trackActivity(ActivityRequest request) {
        if (!userValidationService.validateUser(request.getUserId())) {
            throw new RuntimeException("User not found with id: " + request.getUserId());
        }
        Activity activity = Activity.builder()
                .userId(request.getUserId())
                .type(request.getType())
                .caloriesBurned(request.getCaloriesBurned())
                .additionalMatrix(request.getAdditionalMatrix())
                .startTime(request.getStartTime())
                .duration(request.getDuration())
                .build();
        Activity savedActivity = activityRepo.save(activity);
        try {
            kafkaTemplate.send(topicName, savedActivity.getUserId(), savedActivity);
            log.info("Kafka activity event published successfully");
        } catch (Exception ex) {
            log.error("Kafka publish failed", ex);
        }
        return ResponseEntity.ok(mapToResponse(savedActivity));
    }

    public List<ActivityResponse> getUserActivities(String userId) {
        return activityRepo.findByUserIdOrderByStartTimeDesc(userId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public ActivityResponse getActivityById(String activityId) {
        return mapToResponse(activityRepo.findById(activityId)
                .orElseThrow(() -> new RuntimeException("Activity not found with id: " + activityId)));
    }

    // ─── Admin Tracking Methods ─────────────────────────────────────────

    public List<ActivityResponse> getAllActivitiesForAdmin(String typeStr, String userId) {
        List<Activity> activities;
        if (userId != null && !userId.isBlank()) {
            activities = activityRepo.findByUserIdOrderByStartTimeDesc(userId);
        } else if (typeStr != null && !typeStr.isBlank()) {
            ActivityType type = ActivityType.valueOf(typeStr.toUpperCase());
            activities = activityRepo.findByTypeOrderByCreatedAtDesc(type);
        } else {
            activities = activityRepo.findAllByOrderByCreatedAtDesc();
        }
        return activities.stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    public List<ActivityResponse> getUserActivitiesForAdmin(String userId) {
        return activityRepo.findByUserIdOrderByStartTimeDesc(userId).stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
    }

    public AdminActivityStatsResponse getAdminActivityStats() {
        List<Activity> allActivities = activityRepo.findAll();

        long totalActivities = allActivities.size();
        long totalCalories = 0;
        long totalDuration = 0;
        Set<String> distinctUsers = new HashSet<>();
        Map<String, Long> countByType = new HashMap<>();

        for (Activity a : allActivities) {
            if (a.getUserId() != null) distinctUsers.add(a.getUserId());
            if (a.getCaloriesBurned() != null) totalCalories += a.getCaloriesBurned();
            if (a.getDuration() != null) totalDuration += a.getDuration();
            String typeName = a.getType() != null ? a.getType().name() : "OTHER";
            countByType.put(typeName, countByType.getOrDefault(typeName, 0L) + 1);
        }

        List<ActivityResponse> recent = allActivities.stream()
                .sorted((a, b) -> {
                    LocalDateTime ta = a.getCreatedAt() != null ? a.getCreatedAt() : a.getStartTime();
                    LocalDateTime tb = b.getCreatedAt() != null ? b.getCreatedAt() : b.getStartTime();
                    if (ta == null && tb == null) return 0;
                    if (ta == null) return 1;
                    if (tb == null) return -1;
                    return tb.compareTo(ta);
                })
                .limit(10)
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        return AdminActivityStatsResponse.builder()
                .totalActivities(totalActivities)
                .totalCaloriesBurned(totalCalories)
                .totalDurationMinutes(totalDuration)
                .totalActiveUsers(distinctUsers.size())
                .activityCountByType(countByType)
                .recentActivities(recent)
                .build();
    }

    public List<UserActivitySummaryResponse> getAllUsersActivitySummaries() {
        List<Activity> allActivities = activityRepo.findAll();
        Map<String, List<Activity>> byUser = allActivities.stream()
                .filter(a -> a.getUserId() != null)
                .collect(Collectors.groupingBy(Activity::getUserId));

        List<UserActivitySummaryResponse> summaries = new ArrayList<>();
        for (Map.Entry<String, List<Activity>> entry : byUser.entrySet()) {
            summaries.add(buildUserSummary(entry.getKey(), entry.getValue()));
        }
        return summaries;
    }

    public UserActivitySummaryResponse getUserActivitySummary(String userId) {
        List<Activity> userActivities = activityRepo.findByUserId(userId);
        return buildUserSummary(userId, userActivities);
    }

    private UserActivitySummaryResponse buildUserSummary(String userId, List<Activity> activities) {
        long totalCalories = 0;
        long totalDuration = 0;
        Map<String, Long> countByType = new HashMap<>();
        LocalDateTime lastActive = null;

        for (Activity a : activities) {
            if (a.getCaloriesBurned() != null) totalCalories += a.getCaloriesBurned();
            if (a.getDuration() != null) totalDuration += a.getDuration();
            String typeName = a.getType() != null ? a.getType().name() : "OTHER";
            countByType.put(typeName, countByType.getOrDefault(typeName, 0L) + 1);

            LocalDateTime at = a.getStartTime() != null ? a.getStartTime() : a.getCreatedAt();
            if (at != null) {
                if (lastActive == null || at.isAfter(lastActive)) {
                    lastActive = at;
                }
            }
        }

        return UserActivitySummaryResponse.builder()
                .userId(userId)
                .totalActivities(activities.size())
                .totalCaloriesBurned(totalCalories)
                .totalDurationMinutes(totalDuration)
                .activityCountByType(countByType)
                .lastActiveAt(lastActive)
                .build();
    }

    public ActivityResponse mapToResponse(Activity activity) {
        ActivityResponse response = new ActivityResponse();
        response.setId(activity.getId());
        response.setUserId(activity.getUserId());
        response.setType(activity.getType());
        response.setDuration(activity.getDuration());
        response.setCaloriesBurned(activity.getCaloriesBurned());
        response.setStartTime(activity.getStartTime());
        response.setAdditionalMatrix(activity.getAdditionalMatrix());
        response.setCreatedAt(activity.getCreatedAt());
        response.setUpdatedAt(activity.getUpdatedAt());
        return response;
    }
}
