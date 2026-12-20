package com.campusresolve.model;

/**
 * Audit trail entry tracking every status change, edit, or priority review.
 */
public class ResolutionEvent {

    private long historyId;
    private String complaintId;
    private String eventTime;
    private String oldStatus;
    private String newStatus;
    private String note;
    private String actorUserId;

    public ResolutionEvent() {}

    public ResolutionEvent(long historyId, String complaintId, String eventTime,
                           String oldStatus, String newStatus, String note) {
        this(historyId, complaintId, eventTime, oldStatus, newStatus, note, null);
    }

    public ResolutionEvent(long historyId, String complaintId, String eventTime,
                           String oldStatus, String newStatus, String note, String actorUserId) {
        this.historyId = historyId;
        this.complaintId = complaintId;
        this.eventTime = eventTime;
        this.oldStatus = oldStatus;
        this.newStatus = newStatus;
        this.note = note;
        this.actorUserId = actorUserId;
    }

    public long getHistoryId() { return historyId; }
    public void setHistoryId(long historyId) { this.historyId = historyId; }

    public String getComplaintId() { return complaintId; }
    public void setComplaintId(String complaintId) { this.complaintId = complaintId; }

    public String getEventTime() { return eventTime; }
    public void setEventTime(String eventTime) { this.eventTime = eventTime; }

    public String getOldStatus() { return oldStatus; }
    public void setOldStatus(String oldStatus) { this.oldStatus = oldStatus; }

    public String getNewStatus() { return newStatus; }
    public void setNewStatus(String newStatus) { this.newStatus = newStatus; }

    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }

    public String getActorUserId() { return actorUserId; }
    public void setActorUserId(String actorUserId) { this.actorUserId = actorUserId; }
}
