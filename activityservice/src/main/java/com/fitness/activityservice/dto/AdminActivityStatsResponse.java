package com.fitness.activityservice.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminActivityStatsResponse {
    private long totalActivities;
    private long totalCaloriesBurned;
    private long totalDurationMinutes;
    private long totalActiveUsers;
    private Map<String, Long> activityCountByType;
    private List<ActivityResponse> recentActivities;
}
