package ats.catalog;

import ats.domain.Activity;
import ats.domain.UnitOfWork;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Pure Fabrication: one place that records activities for accountability. */
public class ActivityLog {
    private final List<Activity> activities = new ArrayList<>();
    private final UnitOfWork uow;
    private final Clock clock;

    public ActivityLog(UnitOfWork uow, Clock clock) {
        this.uow = uow;
        this.clock = clock;
    }

    /** subjectId and relatedId are optional (null); the description is built from the parts that are there. */
    public void record(String userId, String action, String subjectId, String relatedId) {
        Activity activity = new Activity(LocalDate.now(clock), LocalTime.now(clock).truncatedTo(ChronoUnit.SECONDS), userId,
                action, subjectId, relatedId, Stream.of(action, subjectId, relatedId)
                        .filter(Objects::nonNull).collect(Collectors.joining(" ")));
        activities.add(activity);
        uow.registerNew(activity);
    }

    public void add(Activity activity) {
        activities.add(activity);
    }

    /** CO30: the activities between the two dates, both included; null means no limit. */
    public List<Activity> getActivities(LocalDate from, LocalDate to) {
        return activities.stream()
                .filter(a -> (from == null || !a.getDate().isBefore(from)) && (to == null || !a.getDate().isAfter(to)))
                .collect(Collectors.toList());
    }
}
