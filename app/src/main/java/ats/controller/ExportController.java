package ats.controller;

import ats.catalog.AppointmentRegistry;
import ats.catalog.PatientRegistry;
import ats.catalog.ProfessionalRegistry;
import ats.catalog.SpecialtyCatalog;
import ats.domain.Appointment;
import ats.domain.CalendarEvent;
import ats.domain.CalendarExportGateway;
import ats.domain.ExportFilter;
import ats.domain.Permission;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static ats.controller.Lookup.require;

/** Export appointments to iCalendar for a professional, a patient or a type of referral. */
public class ExportController {
    private final AppointmentRegistry appointments;
    private final PatientRegistry patients;
    private final ProfessionalRegistry professionals;
    private final SpecialtyCatalog specialties;
    private final CalendarExportGateway gateway;
    private final Session session;
    private final Clock clock;

    public ExportController(AppointmentRegistry appointments, PatientRegistry patients, ProfessionalRegistry professionals,
                            SpecialtyCatalog specialties, CalendarExportGateway gateway, Session session, Clock clock) {
        this.appointments = appointments;
        this.patients = patients;
        this.professionals = professionals;
        this.specialties = specialties;
        this.gateway = gateway;
        this.session = session;
        this.clock = clock;
    }

    /**
     * startDate null means from today. For REFERRAL_TYPE, filterValue is the specialty requested, null for all referrals.
     * Returns the number of appointments written; with 0, no file is written.
     */
    public int exportAppointments(ExportFilter filter, String filterValue, LocalDate startDate, String filePath) {
        session.require(Permission.EXPORT_CALENDAR);
        String subjectId = checkFilterValue(filter, filterValue);
        LocalDate from = startDate == null ? LocalDate.now(clock) : startDate;
        boolean includePatientName = filter != ExportFilter.PROFESSIONAL;

        List<CalendarEvent> events = new ArrayList<>();
        for (Appointment a : appointments.findMatching(filter, filterValue, from)) {
            if (!a.isCancelled()) {
                events.add(a.toCalendarEvent(includePatientName));
            }
        }
        if (events.isEmpty()) {
            return 0;
        }
        gateway.export(events, filePath);
        String action = filter != ExportFilter.REFERRAL_TYPE ? "EXPORT_CALENDAR"
                : "EXPORT_CALENDAR REFERRALS " + (filterValue == null ? "all" : subjectId);
        session.logAndCommit(action + " (" + events.size() + " appointments)",
                filter == ExportFilter.REFERRAL_TYPE ? null : subjectId, null);
        return events.size();
    }

    /** Refuses an unknown value and returns it as the system writes it. */
    private String checkFilterValue(ExportFilter filter, String value) {
        return switch (filter) {
            case PROFESSIONAL -> require(professionals.findById(value), "unknown professional " + value).getProfessionalId();
            case PATIENT -> require(patients.findById(value), "unknown patient " + value).getPatientId();
            case REFERRAL_TYPE -> value == null ? null
                    : require(specialties.findByName(value), "unknown specialty " + value).getName();
        };
    }
}
