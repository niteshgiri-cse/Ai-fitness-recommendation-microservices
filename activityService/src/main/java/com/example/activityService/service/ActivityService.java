package com.example.activityService.service;

import com.example.activityService.dto.ActivityRequest;
import com.example.activityService.dto.ActivityResponse;
import com.example.activityService.model.Activity;
import com.example.activityService.repository.ActivityRepository;
import lombok.RequiredArgsConstructor;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ActivityService {

    private final ActivityRepository activityRepository;
    private final UserValidationService userValidationService;
    private final KafkaTemplate<String,Activity> kafkaTemplate;
    @Value("${app.kafka.topic-name}")
    private String topicName;
    public ActivityResponse trackActivity(ActivityRequest request) {
       boolean isValidUser= userValidationService.validateUser(request.getUserId());
        if(!isValidUser) throw  new RuntimeException("Invalid user: "+request.getUserId());
        Activity activity= Activity.builder()
                .userId(request.getUserId())
                .type(request.getType())
                .duration(request.getDuration())
                .caloriesBurned(request.getCaloriesBurned())
                .startTime(request.getStartTime())
                .additionalMetrics(request.getAdditionalMetrics())
                .build();
        Activity saveActivity=activityRepository.save(activity);

        try{
            kafkaTemplate.send(topicName, saveActivity.getUserId(),saveActivity);
        } catch (RuntimeException e) {
            throw new RuntimeException(e);
        }
        return mapToResponse(saveActivity);
    }

    private ActivityResponse mapToResponse(Activity activity) {
        ActivityResponse response=new ActivityResponse();
        response.setId(activity.getId());
        response.setUserId(activity.getUserId());
        response.setType(activity.getType());
        response.setDuration(activity.getDuration());
        response.setCaloriesBurned(activity.getCaloriesBurned());
        response.setStartTime(activity.getStartTime());
        response.setAdditionalMetrics(activity.getAdditionalMetrics());
        response.setCreateAt(activity.getCreateAt());
        response.setUpdatedAt(activity.getUpdatedAt());
        return response;
    }
}
