package ats.ui;

import ats.domain.BookingException;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Scanner;
import java.util.Set;
import java.util.function.Function;

/** Reads typed values. An invalid value is asked again; a blank required value cancels the operation. */
class Console {
    /** The input (a file piped to the program) has no more lines. */
    static class InputEnded extends RuntimeException {
        private static final long serialVersionUID = 1L;
    }

    private final Scanner in = new Scanner(System.in, "UTF-8");
    private final boolean echo = System.console() == null; // so that the transcript of a piped run is readable

    private String read(String prompt) {
        System.out.print(prompt + ": ");
        if (!in.hasNextLine()) {
            throw new InputEnded();
        }
        String line = in.nextLine().trim();
        if (echo) {
            System.out.println(line);
        }
        return line;
    }

    /** Null when blank. */
    String optional(String prompt) {
        String v = read(prompt);
        return v.isEmpty() ? null : v;
    }

    String required(String prompt) {
        return require(prompt, optional(prompt));
    }

    String orDefault(String prompt, String defaultValue) {
        String v = read(prompt + " [" + defaultValue + "]");
        return v.isEmpty() ? defaultValue : v;
    }

    LocalDate date(String prompt) {
        return require(prompt, optionalDate(prompt));
    }

    LocalDate optionalDate(String prompt) {
        return parse(prompt + " (YYYY-MM-DD)", LocalDate::parse, "use the form YYYY-MM-DD and an existing date");
    }

    LocalTime time(String prompt) {
        return require(prompt, optionalTime(prompt));
    }

    LocalTime optionalTime(String prompt) {
        return parse(prompt + " (HH:MM)", LocalTime::parse, "use the form HH:MM, for example 09:30");
    }

    int number(String prompt, int min, int max) {
        return require(prompt, optionalNumber(prompt, min, max));
    }

    Integer optionalNumber(String prompt, int min, int max) {
        return parse(prompt, s -> {
            int n = Integer.parseInt(s);
            if (n < min || n > max) {
                throw new IllegalArgumentException();
            }
            return n;
        }, "enter a number from " + min + " to " + max);
    }

    boolean yes(String prompt) {
        return require(prompt, parse(prompt + " (Y/N)", s -> {
            char c = Character.toUpperCase(s.charAt(0));
            if (c != 'Y' && c != 'N') {
                throw new IllegalArgumentException();
            }
            return c == 'Y';
        }, "answer Y or N"));
    }

    <E extends Enum<E>> E choice(String prompt, Class<E> type) {
        List<E> values = Arrays.asList(type.getEnumConstants());
        for (int i = 0; i < values.size(); i++) {
            System.out.println("  " + (i + 1) + ". " + values.get(i));
        }
        return values.get(number(prompt + " (number)", 1, values.size()) - 1);
    }

    /** Values separated by commas. */
    List<String> list(String prompt, String defaultValue) {
        String text = defaultValue.isEmpty() ? optional(prompt) : orDefault(prompt, defaultValue);
        List<String> values = new ArrayList<>();
        if (text != null) {
            for (String part : text.split(",")) {
                if (!part.isBlank()) {
                    values.add(part.trim());
                }
            }
        }
        return values;
    }

    Set<DayOfWeek> daysOfWeek(String prompt) {
        return require(prompt, parse(prompt, Console::parseDays, "use MON, TUE, WED, THU, FRI, SAT, SUN"));
    }

    private static Set<DayOfWeek> parseDays(String text) {
        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        for (String part : text.toUpperCase(Locale.ROOT).split("[,\\s]+")) {
            days.add(Arrays.stream(DayOfWeek.values())
                    .filter(d -> part.length() >= 2 && d.name().startsWith(part))
                    .findFirst().orElseThrow(IllegalArgumentException::new));
        }
        return days;
    }

    /** Null when blank; asks again when the parser refuses the text. */
    private <T> T parse(String prompt, Function<String, T> parser, String help) {
        while (true) {
            String v = optional(prompt);
            if (v == null) {
                return null;
            }
            try {
                return parser.apply(v);
            } catch (DateTimeParseException | IllegalArgumentException e) {
                System.out.println("  Invalid value: " + help + ".");
            }
        }
    }

    private static <T> T require(String prompt, T value) {
        if (value == null) {
            throw new BookingException("operation cancelled (" + prompt + " is required)");
        }
        return value;
    }
}
