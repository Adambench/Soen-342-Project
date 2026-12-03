package ats;

import ats.persistence.Database;
import ats.persistence.PersistenceException;
import ats.ui.ClinicCLI;

import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeParseException;

/**
 * Starts the CLI. Options:
 * --db=FILE           the SQLite file (default data/ats.db)
 * --today=YYYY-MM-DD  pretend it is this day, to demonstrate arrivals and exports with prepared data
 */
public class Main {
    private static final ZoneId CLINIC_ZONE = ZoneId.of("America/Toronto");

    public static void main(String[] args) {
        System.setOut(new PrintStream(System.out, true, StandardCharsets.UTF_8));
        String dbFile = "data/ats.db";
        Clock clock = Clock.system(CLINIC_ZONE);
        try {
            for (String arg : args) {
                if (arg.startsWith("--db=")) {
                    dbFile = arg.substring("--db=".length());
                } else if (arg.startsWith("--today=")) {
                    LocalDate today = LocalDate.parse(arg.substring("--today=".length()));
                    ZonedDateTime now = ZonedDateTime.now(clock);
                    clock = Clock.offset(clock, Duration.between(now, now.with(today)));
                } else {
                    System.out.println("Unknown option " + arg + " (use --db=FILE or --today=YYYY-MM-DD)");
                    return;
                }
            }
            try (Database db = new Database(dbFile)) {
                new ClinicCLI(new Clinic(db, clock), clock).run();
            }
        } catch (DateTimeParseException e) {
            System.out.println("Use --today=YYYY-MM-DD");
        } catch (PersistenceException e) {
            System.out.println("Database error, the program stops: " + e.getMessage());
            System.exit(1);
        }
    }
}
