package ats.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/** A predefined room, piece of equipment or role that some medical services need. */
public class Resource {
    private final String resourceId;
    private final String name;
    private final ResourceType type;
    private final Set<Appointment> reservations = new LinkedHashSet<>();

    public Resource(String resourceId, String name, ResourceType type) {
        this.resourceId = resourceId;
        this.name = name;
        this.type = type;
    }

    /** "No resources may be double booked." The appointment given as "except" is ignored (used when rescheduling). */
    public boolean isFree(LocalDate date, LocalTime start, LocalTime end, Appointment except) {
        return reservations.stream().noneMatch(a -> a != except && a.overlaps(date, start, end));
    }

    void reserve(Appointment a) {
        if (!isFree(a.getDate(), a.getStartTime(), a.getEndTime(), a)) {
            throw new BookingException("required resource unavailable (" + name + ")");
        }
        reservations.add(a);
    }

    void release(Appointment a) {
        reservations.remove(a);
    }

    /** Called when the resource is removed. */
    public void retire() {
        reservations.forEach(a -> a.forget(this));
        reservations.clear();
    }

    public boolean isReservedFrom(LocalDate today) {
        return reservations.stream().anyMatch(a -> a.isUpcoming() && !a.getDate().isBefore(today));
    }

    public String getResourceId() { return resourceId; }
    public String getName() { return name; }
    public ResourceType getType() { return type; }
    public Set<Appointment> getReservations() { return Collections.unmodifiableSet(reservations); }

    @Override
    public String toString() {
        return resourceId + " " + name + " (" + type + ")";
    }
}
