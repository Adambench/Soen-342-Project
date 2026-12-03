package ats;

import ats.domain.ExportFilter;
import ats.domain.BookingException;
import net.fortuna.ical4j.data.CalendarBuilder;
import net.fortuna.ical4j.data.ParserException;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.component.VEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalendarExportTest extends ClinicTestBase {
    private String file;

    @BeforeEach
    void bookThree() {
        file = dir.resolve("out/calendar.ics").toString();
        referToCardiology(emilie);
        bookFamily(emilie, "09:00");              // A1
        bookCardiology(emilie, NOV4, "14:00");    // A2
        bookFamily(olivier, "09:30");             // A3
    }

    /** The exported text, with the long lines that iCalendar folds joined again. */
    private String text() throws IOException {
        String s = Files.readString(java.nio.file.Path.of(file));
        for (String secret : List.of("LAVE90550112", "Sun Life", "RAMQ", "514-555", "chest pain", "Jeanne Roy")) {
            assertFalse(s.replaceAll("\r?\n[ \t]", "").contains(secret), secret);
        }
        return s.replaceAll("\r?\n[ \t]", "");
    }

    private List<String> uids() throws IOException, ParserException {
        Calendar c = new CalendarBuilder().build(new StringReader(text()));
        return c.<VEvent>getComponents("VEVENT").stream().map(e -> e.getUid().get().getValue().replace("@ats.clinic", "")).toList();
    }

    @Test
    void professionalCalendarHasNoPatientName() throws Exception {
        assertEquals(2, clinic.exportController.exportAppointments(ExportFilter.PROFESSIONAL, TREMBLAY, null, file));
        assertEquals(List.of("A1", "A3"), uids());
        String s = text();
        for (String name : List.of("Lavoie", "milie", "Olivier", "Côté")) {
            assertFalse(s.contains(name), name);
        }
        assertTrue(s.startsWith("BEGIN:VCALENDAR"));
        assertTrue(s.contains("SUMMARY:Dr. Tremblay - General consultation"), s);
        assertTrue(s.contains("DTSTART;TZID=America/Toronto:20261102T090000"), s);
        assertTrue(s.contains("DTEND;TZID=America/Toronto:20261102T093000"), s);
        assertTrue(s.contains("BEGIN:VTIMEZONE") && s.contains("TZID:America/Toronto"), s);
    }

    @Test
    void patientCalendar() throws Exception {
        assertEquals(2, clinic.exportController.exportAppointments(ExportFilter.PATIENT, "P1", null, file));
        assertEquals(List.of("A1", "A2"), uids());
        assertTrue(text().contains("Émilie Lavoie"));
        assertFalse(text().contains("Côté"));
    }

    @Test
    void referralCalendar() throws Exception {
        assertEquals(1, clinic.exportController.exportAppointments(ExportFilter.REFERRAL_TYPE, "Cardiology", null, file));
        assertEquals(List.of("A2"), uids());
        assertTrue(text().contains("Lavoie")); // only a professional's calendar omits the name
        assertEquals(1, clinic.exportController.exportAppointments(ExportFilter.REFERRAL_TYPE, null, null, file));
        assertEquals(0, clinic.exportController.exportAppointments(ExportFilter.REFERRAL_TYPE, "Dermatology", null, file));
        assertThrows(BookingException.class, () -> clinic.exportController.exportAppointments(ExportFilter.REFERRAL_TYPE, "Magic", null, file));
    }

    @Test
    void fromTodayUnlessAStartDateIsGiven_andWithoutCancelledOnes() throws Exception {
        restartAt(NOV3);
        assertEquals(1, clinic.exportController.exportAppointments(ExportFilter.PATIENT, "P1", null, file));
        assertEquals(List.of("A2"), uids());
        assertEquals(2, clinic.exportController.exportAppointments(ExportFilter.PATIENT, "P1", NOV2, file));
        clinic.appointmentController.cancelAppointment("A1");
        clinic.exportController.exportAppointments(ExportFilter.PATIENT, "P1", NOV2, file);
        assertEquals(List.of("A2"), uids());
        assertEquals(0, clinic.exportController.exportAppointments(ExportFilter.PATIENT, "P2", null, file));
    }
}
