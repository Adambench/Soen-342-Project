package ats.domain;

import java.time.LocalDateTime;

/**
 * What leaves the clinic about an appointment. It has no field for RAMQ numbers, insurance, referral reasons or
 * diagnoses. The description holds the appointment's additional notes (sd_export_ical).
 */
public class CalendarEvent {
    private final String uid;
    private final String summary;
    private final LocalDateTime start;
    private final LocalDateTime end;
    private final String location;
    private final String description;

    CalendarEvent(String uid, String summary, LocalDateTime start, LocalDateTime end, String location, String description) {
        this.uid = uid;
        this.summary = summary;
        this.start = start;
        this.end = end;
        this.location = location;
        this.description = description;
    }

    public String getUid() { return uid; }
    public String getSummary() { return summary; }
    public LocalDateTime getStart() { return start; }
    public LocalDateTime getEnd() { return end; }
    public String getLocation() { return location; }
    public String getDescription() { return description; }
}
