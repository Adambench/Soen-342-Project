package ats.domain;

import java.util.List;

/** Gateway (Fowler) to the external calendar format. The domain does not know which iCalendar library is behind it. */
public interface CalendarExportGateway {
    void export(List<CalendarEvent> events, String filePath);
}
