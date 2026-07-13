package com.fitness.activityservice.service;

import com.fitness.activityservice.dto.ActivityRequest;
import com.fitness.activityservice.dto.ActivityResponse;
import com.fitness.activityservice.model.Activity;
import com.fitness.activityservice.repository.ActivityRepo;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ActivityService {

    public final ActivityRepo activityRepo;
    public final UserValidationService userValidationService;
    private final KafkaTemplate<String,Activity> kafkaTemplate;

    public ActivityService(ActivityRepo activityRepo, UserValidationService userValidationService, KafkaTemplate<String, Activity> kafkaTemplate) {
        this.activityRepo = activityRepo;
        this.userValidationService = userValidationService;
        this.kafkaTemplate = kafkaTemplate;
    }

    @Value("${kafka.topic.name}")
    private String topicName;

    public ResponseEntity<ActivityResponse> trackActivity(ActivityRequest request) {
        if(!userValidationService.validateUser(request.getUserId())){
            throw new RuntimeException("User Not found with id : "+request.getUserId());
        }
       Activity activity= Activity.builder()
                .userId(request.getUserId())
                .type(request.getType())
                .caloriesBurned(request.getCaloriesBurned())
                .additionalMatrix(request.getAdditionalMatrix())
                .startTime(request.getStartTime())
                .duration(request.getDuration()).build();
       Activity savedActivity= activityRepo.save(activity);
       try {
           kafkaTemplate.send(topicName, savedActivity.getUserId(), savedActivity);
           log.info("kafka execution success");
       }catch (Exception ex){
           ex.printStackTrace();
       }
        return ResponseEntity.ok(mapToResponse(savedActivity));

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

    public List<ActivityResponse> getUserActivities(String userId) {

       return activityRepo.findByUserId(userId).stream().map(this::mapToResponse).collect(Collectors.toList());
    }

    public ActivityResponse getActivityById(String activityId) {
        return mapToResponse(activityRepo.findById(activityId).orElseThrow(()->new RuntimeException("activity not found with this id")));
    }
}
