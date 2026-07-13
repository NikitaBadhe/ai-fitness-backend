package com.fitness.aiservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitness.aiservice.model.Activity;

import com.fitness.aiservice.model.AiRecommendations;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.common.protocol.types.Field;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@Slf4j
public class ActivityAIService {

    private final GeminiService geminiService;

    public ActivityAIService(GeminiService geminiService) {
        this.geminiService = geminiService;
    }

    public AiRecommendations generateRecommendation(Activity activity){
        String prompt=createPromptForActivity(activity);
        String aiResponse=geminiService.generateRecommendation(prompt);
//        log.info("RESPONSE FROMAI {} ",geminiService.generateRecommendation(AiResponse));
        return processAiResponse(activity,aiResponse);
    }

    private AiRecommendations processAiResponse(Activity activity, String aiResponse){
        try {
            ObjectMapper objectMapper=new ObjectMapper();
            JsonNode rootNode=objectMapper.readTree(aiResponse); //convert response json which is in string into json tree
            JsonNode textNode=rootNode.path("candidates")
                    .get(0)
                    .path("content")
                    .get("parts")
                    .get(0)
                    .path("text");

            String cleanJson=textNode.asText().replaceAll("\\n```","").replaceAll("```json\\n","");
            JsonNode analysisJson=objectMapper.readTree(cleanJson);
            JsonNode analysisNode=analysisJson.path("analysis");
            StringBuilder fullAnalysis=new StringBuilder();
            addAnalysisSection(fullAnalysis,analysisNode,"overall","Overall");
            addAnalysisSection(fullAnalysis,analysisNode,"pace","Pace");
            addAnalysisSection(fullAnalysis,analysisNode,"heartRate","HeartRate");
            addAnalysisSection(fullAnalysis,analysisNode,"caloriesBurned","CaloriesBurned");
            List<String> improvements=extractImprovements(analysisJson.path("improvements"));
            List<String> suggestions=extractSuggestions(analysisJson.path("suggestions"));

            List<String> safty=extractSafty(analysisJson.path("safety"));

            AiRecommendations recommendations=AiRecommendations.builder()
                    .activityId(activity.getId())
                    .userId(activity.getUserId())
                    .improvements(improvements)
                    .suggestions(suggestions)
                    .recommendation(String.valueOf(fullAnalysis))
                    .safety(safty)
                    .createdAt(LocalDateTime.now(ZoneId.of("Asia/Kolkata")))
                    .updatedAt(LocalDateTime.now(ZoneId.of("Asia/Kolkata")))
                    .build();

            log.info("final result is here : {}",recommendations);
            return recommendations;
        } catch (Exception e){
            e.printStackTrace();
            return defaultRecommondations(activity);
        }

    }

    private AiRecommendations defaultRecommondations(Activity activity) {
        return AiRecommendations.builder()
                .activityId(activity.getId())
                .userId(activity.getUserId())
                .improvements(List.of(
                        "Maintain consistency in your workout schedule.",
                        "Focus on gradual progress rather than intensity increases.",
                        "Track your activity metrics regularly to monitor improvement."
                ))
                .suggestions(List.of(
                        "Include 5–10 minutes of warm-up before each workout.",
                        "Stay hydrated throughout the day and during exercise.",
                        "Consider consulting a certified fitness trainer for a personalized plan."
                ))
                .recommendation(
                        "Your activity has been recorded successfully. Continue maintaining an active lifestyle and focus on consistent progress toward your fitness goals."
                )
                .safety(List.of(
                        "Stop exercising immediately if you experience dizziness, chest pain, or shortness of breath.",
                        "Ensure proper warm-up and cool-down routines to reduce injury risk.",
                        "Maintain adequate hydration before, during, and after physical activity.",
                        "Allow sufficient recovery time between intense workout sessions.",
                        "Use proper form and technique during exercises to prevent injuries."
                ))
                .createdAt(LocalDateTime.now(ZoneId.of("Asia/Kolkata")))
                .updatedAt(LocalDateTime.now(ZoneId.of("Asia/Kolkata")))
                .build();
    }

    private List<String> extractSafty(JsonNode safetyNode) {
        List<String> safetyList=new ArrayList<>();
        if(safetyNode.isArray()){
            safetyNode.forEach(safety->{
                safetyList.add(safety.textValue());
            });
        }
        return safetyList.isEmpty()?Collections.singletonList(" Follow general safety guidelines. "):safetyList;
    }

    private List<String> extractSuggestions(JsonNode suggestionsNode) {
        List<String> suggestions=new ArrayList<>();
        if(suggestionsNode.isArray()){
            suggestionsNode.forEach(suggestion->{
                        String workout=suggestion.path("workout").textValue();
                        String description=suggestion.path("description").textValue();
                        suggestions.add(String.format("%s : %s",workout,description));
                    });
        }
        return suggestions.isEmpty()?Collections.singletonList("No Any Suggestion is there. "):suggestions;
    }

    private List<String> extractImprovements(JsonNode improvementNodes) {
        List<String> improvements=new ArrayList<>();
        if(improvementNodes.isArray()){
            improvementNodes.forEach(improvement -> {
                String area= improvement.path("area").asText();
                String recommendation= improvement.path("recommendation").asText();
                improvements.add(String.format("%s : %s",area,recommendation));
            });
        }
        return improvements.isEmpty()? Collections.singletonList("No specific improvements to show"):improvements;
    }

    private void addAnalysisSection(StringBuilder fullAnalysis, JsonNode analysisNode, String key, String prefix) {
        if(!analysisNode.path(key).isMissingNode()){
            fullAnalysis.append(prefix).append(analysisNode.path(key).asText()).append("\n\n");
        }
    }

    private String createPromptForActivity(Activity activity) {
        return String.format("""
        Analyze this fitness activity and provide detailed recommendations in the following EXACT JSON format:
        {
          "analysis": {
            "overall": "Overall analysis here",
            "pace": "Pace analysis here",
            "heartRate": "Heart rate analysis here",
            "caloriesBurned": "Calories analysis here"
          },
          "improvements": [
            {
              "area": "Area name",
              "recommendation": "Detailed recommendation"
            }
          ],
          "suggestions": [
            {
              "workout": "Workout name",
              "description": "Detailed workout description"
            }
          ],
          "safety": [
            "Safety point 1",
            "Safety point 2"
          ]
        }

        Analyze this activity:
        Activity Type: %s
        Duration: %d minutes
        Calories Burned: %d
        Additional Metrics: %s
        
        Provide detailed analysis focusing on performance, improvements, next workout suggestions, and safety guidelines.
        Ensure the response follows the EXACT JSON format shown above.
        """,
                activity.getType(),
                activity.getDuration(),
                activity.getCaloriesBurned(),
                activity.getAdditionalMatrix()
        );
    }
}
