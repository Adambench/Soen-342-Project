package ats.domain;

import java.time.LocalDate;
import java.time.LocalTime;

public class Activity {
    private final LocalDate date;
    private final LocalTime time;
    private final String userId;
    private final String action;
    private final String subjectId; // 0..1
    private final String relatedId; // 0..1
    private final String description;

    public Activity(LocalDate date, LocalTime time, String userId, String action, String subjectId, String relatedId,
                    String description) {
        this.date = date;
        this.time = time;
        this.userId = userId;
        this.action = action;
        this.subjectId = subjectId;
        this.relatedId = relatedId;
        this.description = description;
    }

    public LocalDate getDate() { return date; }
    public LocalTime getTime() { return time; }
    public String getUserId() { return userId; }
    public String getAction() { return action; }
    public String getSubjectId() { return subjectId; }
    public String getRelatedId() { return relatedId; }
    public String getDescription() { return description; }

    @Override
    public String toString() {
        return String.format("%s %tT  %-5s %s", date, time, userId, description);
    }
}
