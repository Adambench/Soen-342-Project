package ats.domain;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Pure Fabrication: the scheduling constraints of CO4, shared by booking (UC3), rescheduling (UC7) and
 * follow-ups (UC12).
 */
public class SchedulingPolicy {
    private static final int MAX_PROPOSALS = 5;

    /**
     * Returns the free slot for the request. Throws SlotUnavailableException with alternatives when only the slot is
     * taken. "except" is the appointment being rescheduled, or null.
     */
    public Availability findSlot(Patient p, HealthcareProfessional hp, MedicalService ms, ClinicLocation loc,
                                 LocalDate date, LocalTime time, Appointment except) {
        if (!hp.practisesAt(loc) || !hp.offers(ms)) {
            throw new BookingException("service not offered by this professional at this location");
        }
        if (hasConflict(p, date, time, except)) {
            throw new BookingException("scheduling conflict for patient");
        }
        Availability slot = hp.findFreeSlot(loc, date, time);
        if (slot == null) {
            throw new SlotUnavailableException(proposeSlots(p, hp, ms, loc, date, time, except));
        }
        if (p.overlapsAppointment(slot, except)) {
            throw new BookingException("scheduling conflict for patient");
        }
        return slot;
    }

    /** The next free slots that meet every constraint, including the patient's agenda and the required resources. */
    private List<Availability> proposeSlots(Patient p, HealthcareProfessional hp, MedicalService ms, ClinicLocation loc,
                                            LocalDate date, LocalTime time, Appointment except) {
        return hp.getNextFreeSlots(loc, date, time, Integer.MAX_VALUE).stream() // all, as some are filtered out
                .filter(av -> !p.overlapsAppointment(av, except) && ms.findUnavailableResource(av, except) == null)
                .limit(MAX_PROPOSALS)
                .collect(Collectors.toList());
    }

    /** Patient.hasConflict, except that the appointment being rescheduled does not conflict with its own new time. */
    private boolean hasConflict(Patient p, LocalDate date, LocalTime time, Appointment except) {
        if (except == null) {
            return p.hasConflict(date, time);
        }
        return p.getAppointments().stream().anyMatch(a -> a != except && a.occursAt(date, time));
    }
}
