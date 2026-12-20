package com.campusresolve.api.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "sla_config")
public class SlaConfigEntity {

    @Id
    @Column(name = "priority", length = 16)
    private String priority;

    @Column(name = "deadline_hours", nullable = false)
    private int deadlineHours;

    @Column(name = "updated_at", nullable = false, length = 40)
    private String updatedAt;

    @Column(name = "updated_by", length = 32)
    private String updatedBy;

    public SlaConfigEntity() {}

    public SlaConfigEntity(String priority, int deadlineHours, String updatedAt, String updatedBy) {
        this.priority = priority;
        this.deadlineHours = deadlineHours;
        this.updatedAt = updatedAt;
        this.updatedBy = updatedBy;
    }

    public String getPriority() { return priority; }
    public void setPriority(String priority) { this.priority = priority; }
    public int getDeadlineHours() { return deadlineHours; }
    public void setDeadlineHours(int deadlineHours) { this.deadlineHours = deadlineHours; }
    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }
    public String getUpdatedBy() { return updatedBy; }
    public void setUpdatedBy(String updatedBy) { this.updatedBy = updatedBy; }
}
