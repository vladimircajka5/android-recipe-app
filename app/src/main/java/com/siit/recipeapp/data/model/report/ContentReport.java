package com.siit.recipeapp.data.model.report;

import java.util.Date;

public final class ContentReport {
    public enum Status { NEW, ACCEPTED, REJECTED }

    public final String id;
    public final String reporterId;
    public final String reporterName;
    public final ReportTarget target;
    public final String reason;
    public final Status status;
    public final Date submittedAt;
    public final Date resolvedAt;
    public final String decisionReason;
    public final Date notificationReadAt;

    public ContentReport(String id, String reporterId, String reporterName, ReportTarget target,
                         String reason, Status status, Date submittedAt, Date resolvedAt,
                         String decisionReason, Date notificationReadAt) {
        this.id = id;
        this.reporterId = reporterId;
        this.reporterName = reporterName;
        this.target = target;
        this.reason = reason;
        this.status = status;
        this.submittedAt = submittedAt;
        this.resolvedAt = resolvedAt;
        this.decisionReason = decisionReason;
        this.notificationReadAt = notificationReadAt;
    }
}
