package com.campusresolve.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Single duplicate similarity match returned by Python TF-IDF analyzer.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public class DuplicateMatch {

    @JsonProperty("complaint_id")
    private String complaintId;

    private String title;
    private String building;
    private String location;
    private String category;
    private String status;

    @JsonProperty("text_similarity")
    private double textSimilarity;

    @JsonProperty("location_bonus")
    private double locationBonus;

    @JsonProperty("category_bonus")
    private double categoryBonus;

    @JsonProperty("combined_score")
    private double combinedScore;

    public String getComplaintId() { return complaintId; }
    public void setComplaintId(String complaintId) { this.complaintId = complaintId; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getBuilding() { return building; }
    public void setBuilding(String building) { this.building = building; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public double getTextSimilarity() { return textSimilarity; }
    public void setTextSimilarity(double textSimilarity) { this.textSimilarity = textSimilarity; }

    public double getLocationBonus() { return locationBonus; }
    public void setLocationBonus(double locationBonus) { this.locationBonus = locationBonus; }

    public double getCategoryBonus() { return categoryBonus; }
    public void setCategoryBonus(double categoryBonus) { this.categoryBonus = categoryBonus; }

    public double getCombinedScore() { return combinedScore; }
    public void setCombinedScore(double combinedScore) { this.combinedScore = combinedScore; }
}
