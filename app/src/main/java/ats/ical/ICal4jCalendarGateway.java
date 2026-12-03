package ats.ical;

import ats.domain.BookingException;
import ats.domain.CalendarEvent;
import ats.domain.CalendarExportGateway;
import net.fortuna.ical4j.data.CalendarOutputter;
import net.fortuna.ical4j.model.Calendar;
import net.fortuna.ical4j.model.TimeZoneRegistryFactory;
import net.fortuna.ical4j.model.component.Observance;
import net.fortuna.ical4j.model.component.VEvent;
import net.fortuna.ical4j.model.component.VTimeZone;
import net.fortuna.ical4j.model.property.Description;
import net.fortuna.ical4j.model.property.Location;
import net.fortuna.ical4j.model.property.ProdId;
import net.fortuna.ical4j.model.property.TzId;
import net.fortuna.ical4j.model.property.Uid;
import net.fortuna.ical4j.model.property.immutable.ImmutableCalScale;
import net.fortuna.ical4j.model.property.immutable.ImmutableVersion;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.ZoneId;
import java.util.List;

/** The only class that uses iCal4j. Writes a .ics file that Google Calendar, Apple Calendar and Outlook can import. */
public class ICal4jCalendarGateway implements CalendarExportGateway {
    private final ZoneId zone;

    public ICal4jCalendarGateway(ZoneId zone) {
        this.zone = zone;
    }

    @Override
    public void export(List<CalendarEvent> events, String filePath) {
        Calendar calendar = new Calendar();
        calendar.add(new ProdId("-//SOEN 342//Appointment Tracking System//EN"));
        calendar.add(ImmutableVersion.VERSION_2_0);
        calendar.add(ImmutableCalScale.GREGORIAN);
        calendar.add(currentTimeZoneRules());
        events.forEach(e -> calendar.add(toVEvent(e)));

        Path path = Paths.get(filePath);
        try {
            if (path.getParent() != null) {
                Files.createDirectories(path.getParent());
            }
            try (Writer out = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
                new CalendarOutputter().output(calendar, out);
            }
        } catch (IOException e) {
            throw new BookingException("cannot write file " + path.toAbsolutePath());
        }
    }

    private VEvent toVEvent(CalendarEvent e) {
        VEvent event = new VEvent(e.getStart().atZone(zone), e.getEnd().atZone(zone), e.getSummary());
        event.add(new Uid(e.getUid()));
        event.add(new Location(e.getLocation()));
        event.add(new Description(e.getDescription()));
        return event;
    }

    /** iCal4j's definition goes back to 1895. Only the rules still in force (no end date) are written. */
    private VTimeZone currentTimeZoneRules() {
        VTimeZone full = TimeZoneRegistryFactory.getInstance().createRegistry().getTimeZone(zone.getId()).getVTimeZone();
        VTimeZone current = new VTimeZone();
        current.add(new TzId(zone.getId()));
        for (Observance o : full.getObservances()) {
            boolean inForce = o.getProperty("RRULE").map(rule -> !rule.getValue().contains("UNTIL")).orElse(false);
            if (inForce) {
                current.add(o);
            }
        }
        return current;
    }
}
