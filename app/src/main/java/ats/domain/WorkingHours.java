package ats.domain;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Set;

/** The workingHours argument of CO27 and CO28. It is stored as the availabilities it produces. */
public record WorkingHours(String locationId, LocalDate from, LocalDate to, Set<DayOfWeek> days,
                           LocalTime start, LocalTime end, int slotMinutes) {
}
