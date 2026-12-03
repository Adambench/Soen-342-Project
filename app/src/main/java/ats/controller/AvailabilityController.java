package ats.controller;

import ats.catalog.LocationCatalog;
import ats.catalog.ProfessionalRegistry;
import ats.csv.AvailabilityCsvExporter;
import ats.csv.AvailabilityCsvImporter;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.ClinicLocation;
import ats.domain.HealthcareProfessional;
import ats.domain.Permission;
import ats.domain.RecurrencePattern;
import ats.domain.UnitOfWork;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/** Make availability, Search availability, Import / Export availabilities (CSV). */
public class AvailabilityController {
    public static final String NO_MATCHING_PROFESSIONAL = "no matching professional";

    private final ProfessionalRegistry professionals;
    private final LocationCatalog locations;
    private final AvailabilityCsvImporter importer;
    private final AvailabilityCsvExporter exporter;
    private final Session session;
    private final UnitOfWork uow;
    private final List<String> lastSkipped = new ArrayList<>();

    public AvailabilityController(ProfessionalRegistry professionals, LocationCatalog locations,
                                  AvailabilityCsvImporter importer, AvailabilityCsvExporter exporter,
                                  Session session, UnitOfWork uow) {
        this.professionals = professionals;
        this.locations = locations;
        this.importer = importer;
        this.exporter = exporter;
        this.session = session;
        this.uow = uow;
    }

    /** Example: Nov 1-30, WeeklyPattern(MONDAY), 09:00-12:00, 30 min -> 30 slots. Overlapping slots are skipped. */
    public List<Availability> makeAvailability(String professionalId, String locationId, LocalDate startDate,
                                               LocalDate endDate, RecurrencePattern pattern, LocalTime startTime,
                                               LocalTime endTime, int slotMinutes) {
        session.require(Permission.MANAGE_AVAILABILITY);
        HealthcareProfessional hp = professionals.findById(professionalId);
        ClinicLocation loc = locations.findById(locationId);
        if (hp == null || loc == null) {
            throw new BookingException("unknown professional or location");
        }
        if (startDate.isAfter(endDate) || !startTime.isBefore(endTime) || slotMinutes <= 0) {
            throw new BookingException("invalid date or time range");
        }
        lastSkipped.clear();
        if (datesMatching(pattern, startDate, endDate).isEmpty()) {
            throw new BookingException("no date matches the pattern");
        }
        List<Availability> created = new ArrayList<>();
        generate(hp, loc, datesMatching(pattern, startDate, endDate), startTime, endTime, slotMinutes,
                uow, created, lastSkipped);
        if (!created.isEmpty()) {
            hp.addLocation(loc); // may be new for this professional
            uow.registerDirty(hp);
            session.logAndCommit("MAKE_AVAILABILITY (" + created.size() + " slots)", hp.getProfessionalId(), null);
        }
        return created;
    }

    private static List<LocalDate> datesMatching(RecurrencePattern pattern, LocalDate from, LocalDate to) {
        return from.datesUntil(to.plusDays(1)).filter(pattern::occursOn).collect(Collectors.toList());
    }

    /** Adds back-to-back slots on each date to "created", and the ones that overlap to "skipped". */
    static void generate(HealthcareProfessional hp, ClinicLocation loc, List<LocalDate> dates, LocalTime startTime,
                        LocalTime endTime, int slotMinutes, UnitOfWork uow, List<Availability> created,
                         List<String> skipped) {
        for (LocalDate d : dates) {
            for (LocalTime s = startTime; !s.plusMinutes(slotMinutes).isAfter(endTime) && s.plusMinutes(slotMinutes).isAfter(s);
                 s = s.plusMinutes(slotMinutes)) {
                if (hp.hasOverlappingAvailability(d, s, s.plusMinutes(slotMinutes))) {
                    skipped.add(d + " " + s + "-" + s.plusMinutes(slotMinutes));
                    continue;
                }
                Availability av = hp.addAvailability(d, s, s.plusMinutes(slotMinutes), loc);
                created.add(av);
                uow.registerNew(av);
            }
        }
    }

    public List<String> getLastSkipped() {
        return lastSkipped;
    }

    /** All criteria optional (null). Returns open slots sorted by date and start; empty when none. */
    public List<Availability> searchAvailability(String professionalId, String specialty, LocalDate dateFrom,
                                                 LocalDate dateTo, LocalTime timeFrom, LocalTime timeTo) {
        session.require(Permission.SEARCH_AVAILABILITY);
        if (!validateCriteria(dateFrom, dateTo, timeFrom, timeTo)) {
            throw new BookingException("invalid criteria (dateFrom after dateTo, or timeFrom not before timeTo)");
        }
        List<HealthcareProfessional> found = professionals.findProfessionals(professionalId, specialty);
        if (found.isEmpty()) {
            throw new BookingException(NO_MATCHING_PROFESSIONAL);
        }
        List<Availability> open = new ArrayList<>();
        for (HealthcareProfessional hp : found) {
            open.addAll(hp.getOpenAvailabilities(dateFrom, dateTo, timeFrom, timeTo));
        }
        sortByDateAndStartTime(open);
        return open;
    }

    public int importAvailabilities(String filePath) {
        session.require(Permission.MANAGE_AVAILABILITY);
        int imported = importer.importFrom(filePath);
        session.logAndCommit("IMPORT_AVAILABILITIES (" + imported + " slots)", null, null);
        return imported;
    }

    public List<String> getLastImportedProfessionals() {
        return importer.getCreatedProfessionals();
    }

    public List<String> getLastImportedSpecialties() {
        return importer.getCreatedSpecialties();
    }

    public List<String> getLastImportErrors() {
        return importer.getLastErrors();
    }

    public int exportAvailabilities(String filePath) {
        session.require(Permission.MANAGE_AVAILABILITY);
        return exporter.exportTo(filePath);
    }

    private boolean validateCriteria(LocalDate dateFrom, LocalDate dateTo, LocalTime timeFrom, LocalTime timeTo) {
        return (dateFrom == null || dateTo == null || !dateFrom.isAfter(dateTo))
                && (timeFrom == null || timeTo == null || timeFrom.isBefore(timeTo));
    }

    private void sortByDateAndStartTime(List<Availability> s) {
        s.sort(Comparator.comparing(Availability::getDate).thenComparing(Availability::getStartTime));
    }

    /** The open slots shown while booking (UC3 includes Search availability), also to a patient. */
    public List<Availability> openSlotsForBooking(String professionalId, LocalDate from) {
        session.require(Permission.BOOK_APPOINTMENT);
        HealthcareProfessional hp = professionals.findById(professionalId);
        return hp == null ? List.of() : hp.getOpenAvailabilities(from, null, null, null);
    }
}
