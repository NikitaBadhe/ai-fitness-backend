package com.fitness.aiservice.service;

import com.fitness.aiservice.model.Activity;
import com.fitness.aiservice.model.AiRecommendations;
import com.fitness.aiservice.repository.RecommendationRepo;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Service
@AllArgsConstructor
@Slf4j
public class ActivityMessageListener {

    private ActivityAIService activityAIService;
    private RecommendationRepo recommendationRepo;

    @KafkaListener(topics = "new-activity-events" , groupId = "new-activity-processor-group")
    public void processActivity(Activity activity){
        log.info("Received activity for processing : {}",activity.getUserId());
        AiRecommendations recommendations=activityAIService.generateRecommendation(activity);
        log.info("Processing is done for User : {}",recommendations.getUserId());
        AiRecommendations saved = recommendationRepo.save(recommendations);

        log.info("Saved recommendation id : {}", saved.getId());

    }
}
