package com.fitness.aiservice.service;

import com.fitness.aiservice.model.AiRecommendations;
import com.fitness.aiservice.repository.RecommendationRepo;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@AllArgsConstructor
public class RecommendationService {
    private final RecommendationRepo repo;

    public List<AiRecommendations> getUserRecommendations(String userId) {
        List<AiRecommendations> recommendations= repo.findByUserId(userId);
        if(recommendations.isEmpty()){
            throw new RuntimeException("Recommendation not found with userId : "+userId);
        }
        return recommendations;
    }

    public AiRecommendations getActivityRecommendation(String activityId) {

        return repo.findByActivityId(activityId)
                .orElseThrow(()-> new RuntimeException("recommendation not found with activity id : "+activityId));

    }
}
