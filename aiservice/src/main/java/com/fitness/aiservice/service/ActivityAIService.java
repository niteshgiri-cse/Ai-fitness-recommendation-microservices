package com.fitness.aiservice.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitness.aiservice.model.Activity;
import com.fitness.aiservice.model.Recommendation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class ActivityAIService {

    private final GeminiService geminiService;
    private final ObjectMapper mapper;

    public Recommendation generateRecommendation(Activity activity) {

        String prompt = createPromptForActivity(activity);
        String aiResponse = geminiService.getRecommendations(prompt);

        log.info("Response From AI : {}", aiResponse);

        if (aiResponse == null || aiResponse.isBlank() || aiResponse.startsWith("Error")) {
            return createDefaultRecommendation(activity);
        }

        return processAIResponse(activity, aiResponse);
    }

    private Recommendation processAIResponse(Activity activity, String aiResponse) {

        try {

            JsonNode rootNode = mapper.readTree(aiResponse);

            JsonNode candidates = rootNode.path("candidates");

            if (!candidates.isArray() || candidates.isEmpty()) {
                throw new RuntimeException("No candidates returned by Gemini.");
            }

            String jsonContent = candidates.get(0)
                    .path("content")
                    .path("parts")
                    .get(0)
                    .path("text")
                    .asText()
                    .replace("```json", "")
                    .replace("```", "")
                    .trim();

            JsonNode analysisJson = mapper.readTree(jsonContent);
            JsonNode analysisNode = analysisJson.path("analysis");

            StringBuilder fullAnalysis = new StringBuilder();

            addAnalysisSection(fullAnalysis, analysisNode, "overall", "Overall : ");
            addAnalysisSection(fullAnalysis, analysisNode, "pace", "Pace : ");
            addAnalysisSection(fullAnalysis, analysisNode, "heartRate", "Heart Rate : ");
            addAnalysisSection(fullAnalysis, analysisNode, "caloriesBurned", "Calories Burned : ");

            return Recommendation.builder()
                    .activityId(activity.getId())
                    .userId(activity.getUserId())
                    .type(activity.getType().toString())
                    .recommendation(fullAnalysis.toString().trim())
                    .improvements(extractImprovements(analysisJson.path("improvements")))
                    .suggestions(extractSuggestions(analysisJson.path("suggestions")))
                    .safety(extractSafety(analysisJson.path("safety")))
                    .createdAt(LocalDateTime.now())
                    .build();

        } catch (Exception e) {

            log.error("Error while processing AI response", e);
            return createDefaultRecommendation(activity);
        }
    }

    private Recommendation createDefaultRecommendation(Activity activity) {

        return Recommendation.builder()
                .activityId(activity.getId())
                .userId(activity.getUserId())
                .type(activity.getType().toString())
                .recommendation("Unable to generate detailed analysis.")
                .improvements(Collections.singletonList("Continue your current workout routine."))
                .suggestions(Collections.singletonList("Consult a certified fitness trainer for personalized guidance."))
                .safety(Arrays.asList(
                        "Always warm up before exercise.",
                        "Stay hydrated.",
                        "Listen to your body."
                ))
                .createdAt(LocalDateTime.now())
                .build();
    }

    private List<String> extractImprovements(JsonNode node) {

        List<String> improvements = new ArrayList<>();

        if (node.isArray()) {

            node.forEach(item -> improvements.add(
                    item.path("area").asText() + " : " +
                            item.path("recommendation").asText()
            ));
        }

        return improvements.isEmpty()
                ? Collections.singletonList("No specific improvements provided.")
                : improvements;
    }

    private List<String> extractSuggestions(JsonNode node) {

        List<String> suggestions = new ArrayList<>();

        if (node.isArray()) {

            node.forEach(item -> suggestions.add(
                    item.path("workout").asText() + " : " +
                            item.path("description").asText()
            ));
        }

        return suggestions.isEmpty()
                ? Collections.singletonList("No specific suggestions provided.")
                : suggestions;
    }

    private List<String> extractSafety(JsonNode node) {

        List<String> safety = new ArrayList<>();

        if (node.isArray()) {
            node.forEach(item -> safety.add(item.asText()));
        }

        return safety.isEmpty()
                ? Collections.singletonList("Follow general fitness safety guidelines.")
                : safety;
    }

    private void addAnalysisSection(StringBuilder builder,
                                    JsonNode analysis,
                                    String key,
                                    String heading) {

        JsonNode node = analysis.path(key);

        if (!node.isMissingNode() && !node.asText().isBlank()) {

            builder.append(heading)
                    .append(node.asText())
                    .append("\n\n");
        }
    }

    private String createPromptForActivity(Activity activity) {

        return String.format("""
Analyze this fitness activity and return ONLY valid JSON.

{
  "analysis": {
    "overall": "",
    "pace": "",
    "heartRate": "",
    "caloriesBurned": ""
  },
  "improvements": [
    {
      "area": "",
      "recommendation": ""
    }
  ],
  "suggestions": [
    {
      "workout": "",
      "description": ""
    }
  ],
  "safety": [
    ""
  ]
}

Activity Type: %s
Duration: %d minutes
Calories Burned: %d
Additional Metrics: %s

Rules:
1. Return ONLY JSON.
2. Do not use markdown.
3. Do not wrap JSON inside ```json.
4. Do not add explanation outside JSON.
""",
                activity.getType(),
                activity.getDuration(),
                activity.getCaloriesBurned(),
                activity.getAdditionalMetrics()
        );
    }
}