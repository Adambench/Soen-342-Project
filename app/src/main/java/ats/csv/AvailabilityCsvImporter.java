package ats.csv;

import ats.catalog.LocationCatalog;
import ats.catalog.ProfessionalRegistry;
import ats.catalog.SpecialtyCatalog;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.ClinicLocation;
import ats.domain.HealthcareProfessional;
import ats.domain.Specialty;
import ats.domain.UnitOfWork;

import java.util.Arrays;
import java.util.stream.Collectors;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pure Fabrication: reads availabilities from a CSV file.
 * The header is exactly: First Name, Last Name, Title, Specialty, Date, Start, End. The slots are at the default location.
 */
public class AvailabilityCsvImporter {
    static final String[] REQUIRED = {"First Name", "Last Name", "Title", "Specialty", "Date", "Start", "End"};

    private final ProfessionalRegistry professionals;
    private final SpecialtyCatalog specialties;
    private final LocationCatalog locations;
    private final UnitOfWork uow;
    private final List<String> lastErrors = new ArrayList<>();
    private final List<String> createdProfessionals = new ArrayList<>();
    private final List<String> createdSpecialties = new ArrayList<>();

    public AvailabilityCsvImporter(ProfessionalRegistry professionals, SpecialtyCatalog specialties,
                                   LocationCatalog locations, UnitOfWork uow) {
        this.professionals = professionals;
        this.specialties = specialties;
        this.locations = locations;
        this.uow = uow;
    }

    /** Returns the number of rows imported; rejected rows are listed in getLastErrors(). */
    public int importFrom(String filePath) {
        lastErrors.clear();
        createdProfessionals.clear();
        createdSpecialties.clear();
        Path path = Paths.get(filePath);
        List<String> lines;
        try {
            lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new BookingException("cannot read file " + path.toAbsolutePath());
        }
        if (lines.isEmpty()) {
            throw new BookingException("invalid CSV format: file is empty");
        }
        List<String> header = CsvUtil.parseLine(lines.get(0).replace("\uFEFF", "")).stream()
                .map(h -> h.trim().toLowerCase(Locale.ROOT)).collect(Collectors.toList());
        Map<String, Integer> col = new HashMap<>();
        for (String name : REQUIRED) {
            col.put(name.toLowerCase(Locale.ROOT), col.size());
        }
        if (!header.equals(Arrays.stream(REQUIRED).map(n -> n.toLowerCase(Locale.ROOT)).collect(Collectors.toList()))) {
            throw new BookingException("invalid CSV format: the header must be " + String.join(", ", REQUIRED));
        }
        int imported = 0;
        for (int n = 1; n < lines.size(); n++) {
            String line = lines.get(n);
            if (line.isBlank()) {
                continue;
            }
            int lineNo = n + 1;
            try {
                List<String> f = CsvUtil.parseLine(line);
                String first = get(f, col, "first name");
                String last = get(f, col, "last name");
                String title = get(f, col, "title");
                String specialtyName = get(f, col, "specialty");
                LocalDate date = LocalDate.parse(get(f, col, "date"));
                LocalTime start = LocalTime.parse(get(f, col, "start"));
                LocalTime end = LocalTime.parse(get(f, col, "end"));
                if (first.isEmpty() || last.isEmpty() || specialtyName.isEmpty()) {
                    throw new BookingException("name and specialty are required");
                }
                ClinicLocation loc = locations.getDefault();
                // checked before anything is created, so that a rejected row leaves nothing behind
                if (!start.isBefore(end)) {
                    throw new BookingException("start time must be before end time");
                }
                HealthcareProfessional known = professionals.findByName(first, last);
                if (known != null && known.hasOverlappingAvailability(date, start, end)) {
                    throw new BookingException("overlaps an existing slot of " + known.getFullName());
                }
                if (specialties.findByName(specialtyName) == null) {
                    createdSpecialties.add(specialtyName);
                }
                Specialty s = specialties.findOrCreate(specialtyName);
                HealthcareProfessional hp = professionals.findOrCreate(first, last, title, s);
                if (known == null) {
                    createdProfessionals.add(hp.getFullName());
                }
                hp.addLocation(loc);
                Availability av = hp.addAvailability(date, start, end, loc);
                uow.registerNew(av);
                imported++;
            } catch (DateTimeParseException e) {
                lastErrors.add("line " + lineNo + ": bad date or time (" + e.getParsedString() + ")");
            } catch (BookingException | IndexOutOfBoundsException e) {
                lastErrors.add("line " + lineNo + ": " + (e.getMessage() == null ? "missing fields" : e.getMessage()));
            }
        }
        return imported;
    }

    public List<String> getCreatedProfessionals() {
        return createdProfessionals;
    }

    public List<String> getCreatedSpecialties() {
        return createdSpecialties;
    }

    public List<String> getLastErrors() {
        return lastErrors;
    }

    private static String get(List<String> fields, Map<String, Integer> col, String name) {
        return fields.get(col.get(name)).trim();
    }
}
