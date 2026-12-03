package ats.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class HealthcareProfessional extends User implements ReferringProfessional {
    private String firstName;
    private String lastName;
    private String title;
    private String professionalInfo = "";
    private final Set<Specialty> specialties = new LinkedHashSet<>();
    private final Set<ClinicLocation> locations = new LinkedHashSet<>();
    private final List<Availability> availabilities = new ArrayList<>();
    private Supplier<String> slotIds; // set by the catalog that creates or loads the professional

    /** A new professional gets the default professional role (CO27). */
    public HealthcareProfessional(String professionalId, String firstName, String lastName, String title) {
        super(professionalId, Role.HEALTHCARE_PROFESSIONAL);
        rename(firstName, lastName, title);
    }

    public void rename(String firstName, String lastName, String title) {
        this.firstName = firstName;
        this.lastName = lastName;
        this.title = title;
    }

    public boolean practisesAt(ClinicLocation loc) {
        return locations.contains(loc);
    }

    /** A professional offers a service when they have the service's specialty. */
    public boolean offers(MedicalService ms) {
        return hasSpecialty(ms.getSpecialty());
    }

    public boolean hasSpecialty(Specialty s) {
        return specialties.contains(s);
    }

    public boolean hasOverlappingAvailability(LocalDate date, LocalTime start, LocalTime end) {
        return availabilities.stream().anyMatch(av -> !av.isWithdrawn() && av.overlaps(date, start, end));
    }

    /**
     * Creator: the professional creates and owns its slots.
     * Slots of one professional never overlap and hold at most one appointment, so a professional is never double booked.
     */
    public Availability addAvailability(LocalDate date, LocalTime start, LocalTime end, ClinicLocation loc) {
        if (!start.isBefore(end)) {
            throw new BookingException("start time must be before end time");
        }
        if (hasOverlappingAvailability(date, start, end)) {
            throw new BookingException("overlaps an existing slot of " + getFullName());
        }
        return restoreAvailability(slotIds.get(), date, start, end, loc);
    }

    /** A slot read from the database, which already has its id. */
    public Availability restoreAvailability(String availabilityId, LocalDate date, LocalTime start, LocalTime end,
                                            ClinicLocation loc) {
        Availability av = new Availability(availabilityId, this, loc, date, start, end);
        availabilities.add(av);
        return av;
    }

    public void numberSlotsWith(Supplier<String> ids) {
        this.slotIds = ids;
    }

    public Availability findFreeSlot(ClinicLocation loc, LocalDate date, LocalTime time) {
        for (Availability av : availabilities) {
            if (av.getLocation() == loc && av.covers(date, time) && av.isFree()) {
                return av;
            }
        }
        return null;
    }

    /** At most "max" free slots at or after the date and time, earliest first. */
    public List<Availability> getNextFreeSlots(ClinicLocation loc, LocalDate date, LocalTime time, int max) {
        return availabilities.stream()
                .filter(av -> av.getLocation() == loc && av.isFree())
                .filter(av -> av.getDate().isAfter(date)
                        || (av.getDate().equals(date) && !av.getStartTime().isBefore(time)))
                .sorted(Comparator.comparing(Availability::getDate).thenComparing(Availability::getStartTime))
                .limit(max)
                .collect(Collectors.toList());
    }

    public List<Availability> getOpenAvailabilities(LocalDate dateFrom, LocalDate dateTo, LocalTime timeFrom, LocalTime timeTo) {
        return availabilities.stream()
                .filter(av -> av.isOpenWithin(dateFrom, dateTo, timeFrom, timeTo))
                .collect(Collectors.toList());
    }

    /**
     * Replaces specialties and locations (CO28). Refused when a booked or confirmed appointment would no longer fit.
     * Returns the free slots at dropped locations, which are removed from the schedule.
     */
    public List<Availability> updatePractice(Collection<Specialty> newSpecialties, Collection<ClinicLocation> newLocations) {
        for (Availability av : availabilities) {
            Appointment a = av.getAppointment();
            if (a != null && a.isUpcoming()
                    && !(newLocations.contains(a.getLocation()) && newSpecialties.contains(a.getService().getSpecialty()))) {
                throw new BookingException("appointment " + a.getAppointmentId() + " on " + a.getDate()
                        + " does not fit the new specialties or locations");
            }
        }
        specialties.clear();
        specialties.addAll(newSpecialties);
        locations.clear();
        locations.addAll(newLocations);
        return takeOut(availabilities.stream()
                .filter(av -> !locations.contains(av.getLocation()))
                .collect(Collectors.toList()));
    }

    /** Deletes the slots that can be, withdraws those a cancelled appointment refers to. Returns all of them. */
    private List<Availability> takeOut(List<Availability> slots) {
        slots.removeIf(av -> av.getAppointment() != null);
        for (Availability av : slots) {
            if (av.isRemovable()) {
                availabilities.remove(av);
            } else {
                av.withdraw();
            }
        }
        return slots;
    }

    /** Refuses new working hours that would leave a booked or confirmed appointment outside them (CO28). */
    public void checkHours(WorkingHours hours) {
        for (Availability av : outside(hours)) {
            Appointment a = av.getAppointment();
            if (a != null && a.isUpcoming()) {
                throw new BookingException("appointment " + a.getAppointmentId() + " on " + a.getDate()
                        + " does not fit the new working hours");
            }
        }
    }

    /** Takes out the free slots of the date range that fall outside the new working hours. */
    public List<Availability> restrictHours(WorkingHours hours) {
        checkHours(hours);
        return takeOut(outside(hours));
    }

    private List<Availability> outside(WorkingHours hours) {
        return availabilities.stream()
                .filter(av -> !av.getDate().isBefore(hours.from()) && !av.getDate().isAfter(hours.to()))
                .filter(av -> !hours.days().contains(av.getDate().getDayOfWeek())
                        || !av.getLocation().getLocationId().equalsIgnoreCase(hours.locationId())
                        || av.getStartTime().isBefore(hours.start()) || av.getEndTime().isAfter(hours.end()))
                .collect(Collectors.toList());
    }

    public void addSpecialty(Specialty s) { specialties.add(s); }
    public void addLocation(ClinicLocation loc) { locations.add(loc); }

    public String getProfessionalId() { return getUserId(); }
    @Override
    public String getReferrerId() { return getUserId(); }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getTitle() { return title; }
    public String getProfessionalInfo() { return professionalInfo; }
    public void setProfessionalInfo(String info) { this.professionalInfo = info == null ? "" : info; }
    public Set<Specialty> getSpecialties() { return Collections.unmodifiableSet(specialties); }
    public Set<ClinicLocation> getLocations() { return Collections.unmodifiableSet(locations); }
    public List<Availability> getAvailabilities() { return Collections.unmodifiableList(availabilities); }

    @Override
    public String getFullName() {
        return (title == null || title.isEmpty() ? "" : title + " ") + firstName + " " + lastName;
    }

    public String getSpecialtyNames() {
        return specialties.stream().map(Specialty::getName).collect(Collectors.joining(", "));
    }

    @Override
    public String toString() {
        return String.format("%-5s %-34s %-18s at %s, slots: %d%s", getUserId(), getFullName(), getSpecialtyNames(),
                locations.stream().map(ClinicLocation::getLocationId).collect(Collectors.joining(",")), availabilities.size(),
                professionalInfo.isEmpty() ? "" : ", " + professionalInfo);
    }
}
