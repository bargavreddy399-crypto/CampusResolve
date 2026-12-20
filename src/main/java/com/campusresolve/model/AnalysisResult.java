package com.campusresolve.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Validated analysis payload returned by Python analyzer (python/cli.py).
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class AnalysisResult {

    @JsonProperty("predicted_category")
    private String predictedCategory = "Other";

    @JsonProperty("category_confidence")
    private double categoryConfidence;

    @JsonProperty("matched_category_keywords")
    private List<String> matchedCategoryKeywords = new ArrayList<>();

    @JsonProperty("category_scores")
    private Map<String, Integer> categoryScores = new LinkedHashMap<>();

    @JsonProperty("suggested_priority")
    private String suggestedPriority = "Low";

    @JsonProperty("priority_reason")
    private String priorityReason = "";

    @JsonProperty("matched_priority_keywords")
    private List<String> matchedPriorityKeywords = new ArrayList<>();

    @JsonProperty("requires_human_review")
    private boolean requiresHumanReview = true;

    @JsonProperty("similarity_threshold")
    private double similarityThreshold = 0.45;

    @JsonProperty("potential_duplicates")
    private List<DuplicateMatch> potentialDuplicates = new ArrayList<>();

    @JsonProperty("all_similarity_scores")
    private List<DuplicateMatch> allSimilarityScores = new ArrayList<>();

    private String engine = "unknown";
    private List<String> warnings = new ArrayList<>();

    public String getPredictedCategory() { return predictedCategory; }
    public void setPredictedCategory(String predictedCategory) { this.predictedCategory = predictedCategory; }

    public double getCategoryConfidence() { return categoryConfidence; }
    public void setCategoryConfidence(double categoryConfidence) { this.categoryConfidence = categoryConfidence; }

    public List<String> getMatchedCategoryKeywords() { return matchedCategoryKeywords; }
    public void setMatchedCategoryKeywords(List<String> matchedCategoryKeywords) {
        this.matchedCategoryKeywords = matchedCategoryKeywords == null ? new ArrayList<>() : matchedCategoryKeywords;
    }

    public Map<String, Integer> getCategoryScores() { return categoryScores; }
    public void setCategoryScores(Map<String, Integer> categoryScores) {
        this.categoryScores = categoryScores == null ? new LinkedHashMap<>() : categoryScores;
    }

    public String getSuggestedPriority() { return suggestedPriority; }
    public void setSuggestedPriority(String suggestedPriority) { this.suggestedPriority = suggestedPriority; }

    public String getPriorityReason() { return priorityReason; }
    public void setPriorityReason(String priorityReason) { this.priorityReason = priorityReason; }

    public List<String> getMatchedPriorityKeywords() { return matchedPriorityKeywords; }
    public void setMatchedPriorityKeywords(List<String> matchedPriorityKeywords) {
        this.matchedPriorityKeywords = matchedPriorityKeywords == null ? new ArrayList<>() : matchedPriorityKeywords;
    }

    public boolean isRequiresHumanReview() { return requiresHumanReview; }
    public void setRequiresHumanReview(boolean requiresHumanReview) { this.requiresHumanReview = requiresHumanReview; }

    public double getSimilarityThreshold() { return similarityThreshold; }
    public void setSimilarityThreshold(double similarityThreshold) { this.similarityThreshold = similarityThreshold; }

    public List<DuplicateMatch> getPotentialDuplicates() { return potentialDuplicates; }
    public void setPotentialDuplicates(List<DuplicateMatch> potentialDuplicates) {
        this.potentialDuplicates = potentialDuplicates == null ? new ArrayList<>() : potentialDuplicates;
    }

    public List<DuplicateMatch> getAllSimilarityScores() { return allSimilarityScores; }
    public void setAllSimilarityScores(List<DuplicateMatch> allSimilarityScores) {
        this.allSimilarityScores = allSimilarityScores == null ? new ArrayList<>() : allSimilarityScores;
    }

    public String getEngine() { return engine; }
    public void setEngine(String engine) { this.engine = engine; }

    public List<String> getWarnings() { return warnings; }
    public void setWarnings(List<String> warnings) {
        this.warnings = warnings == null ? new ArrayList<>() : warnings;
    }
}
