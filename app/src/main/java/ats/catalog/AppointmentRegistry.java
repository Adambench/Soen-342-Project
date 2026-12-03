package ats.catalog;

import ats.domain.Appointment;
import ats.domain.ExportFilter;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Every appointment by id. */
public class AppointmentRegistry {
    private final Map<String, Appointment> appointments = new LinkedHashMap<>();

    public void add(Appointment a) {
        appointments.put(a.getAppointmentId(), a);
    }

    /**
     * The appointments on or after "from", cancelled ones included, by date and time. filterValue is a professional id,
     * a patient id, or a referral type (null means every appointment booked with a referral).
     */
    public List<Appointment> findMatching(ExportFilter filter, String filterValue, LocalDate from) {
        return appointments.values().stream()
                .filter(a -> !a.getDate().isBefore(from))
                .filter(a -> switch (filter) {
                    case PROFESSIONAL -> a.getProfessional().getProfessionalId().equalsIgnoreCase(filterValue.trim());
                    case PATIENT -> a.getPatient().getPatientId().equalsIgnoreCase(filterValue.trim());
                    case REFERRAL_TYPE -> a.getReferral() != null
                            && (filterValue == null || a.getReferral().getReferralType().equalsIgnoreCase(filterValue.trim()));
                })
                .sorted(Comparator.comparing(Appointment::getDate).thenComparing(Appointment::getStartTime))
                .collect(Collectors.toList());
    }
}
