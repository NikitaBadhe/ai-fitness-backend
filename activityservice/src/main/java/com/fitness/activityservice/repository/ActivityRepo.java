package com.fitness.activityservice.repository;

import com.fitness.activityservice.enums.ActivityType;
import com.fitness.activityservice.model.Activity;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ActivityRepo extends MongoRepository<Activity, String> {
    List<Activity> findByUserId(String userId);
    List<Activity> findByUserIdOrderByStartTimeDesc(String userId);
    List<Activity> findAllByOrderByCreatedAtDesc();
    List<Activity> findByTypeOrderByCreatedAtDesc(ActivityType type);
    long countByUserId(String userId);
}
