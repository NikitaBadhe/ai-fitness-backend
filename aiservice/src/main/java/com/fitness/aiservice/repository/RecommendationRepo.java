package com.fitness.aiservice.repository;

import com.fitness.aiservice.model.AiRecommendations;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface RecommendationRepo extends MongoRepository<AiRecommendations,String> {
    List<AiRecommendations> findByUserId(String userId);

   Optional<AiRecommendations> findByActivityId(String activityId);
}
