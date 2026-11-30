package com.fitness.activityservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserActivitySummaryResponse {
    private String userId;
    private long totalActivities;
    private long totalCaloriesBurned;
    private long totalDurationMinutes;
    private Map<String, Long> activityCountByType;
    private LocalDateTime lastActiveAt;
}
