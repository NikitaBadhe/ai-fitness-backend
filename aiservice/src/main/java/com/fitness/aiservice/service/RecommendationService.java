package com.fitness.aiservice.service;

import com.fitness.aiservice.model.AiRecommendations;
import com.fitness.aiservice.repository.RecommendationRepo;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@AllArgsConstructor
@Slf4j
public class RecommendationService {
    private final RecommendationRepo repo;

    public List<AiRecommendations> getUserRecommendations(String userId) {
        List<AiRecommendations> recommendations = repo.findByUserId(userId);
        if (recommendations == null || recommendations.isEmpty()) {
            return List.of();
        }
        return recommendations;
    }

    public AiRecommendations getActivityRecommendation(String activityId) {
        return repo.findByActivityId(activityId)
                .orElseGet(() -> {
                    log.info("No saved recommendation found for activityId: {}, providing fallback coaching insights", activityId);
                    return AiRecommendations.builder()
                            .activityId(activityId)
                            .recommendation("Workout logged successfully. Your AI Coach is analyzing your performance metrics.")
                            .improvements(List.of("Maintain steady pacing and stay hydrated throughout your routine"))
                            .suggestions(List.of("Incorporate a 5-minute dynamic warm-up before your next session"))
                            .safety(List.of("Ensure proper stretching during cool-down to prevent muscle stiffness"))
                            .build();
                });
    }
}
