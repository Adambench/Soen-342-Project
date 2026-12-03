package ats.domain;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Information Expert / Creator for waiting-list entries. Waiting entries are numbered 1..n, 1 is offered a slot first. */
public class WaitingList {
    private final List<WaitlistEntry> entries = new ArrayList<>();
    private final UnitOfWork uow;
    private final Clock clock;

    private final Function<String, HealthcareProfessional> professionals;
    private final Function<String, Specialty> specialties;
    private final Function<String, Availability> slots;

    /** The three functions resolve ids; the registries are in another package. */
    public WaitingList(UnitOfWork uow, Clock clock, Function<String, HealthcareProfessional> professionals,
                       Function<String, Specialty> specialties, Function<String, Availability> slots) {
        this.uow = uow;
        this.clock = clock;
        this.professionals = professionals;
        this.specialties = specialties;
        this.slots = slots;
    }

    /** professional, specialty, dateFrom and dateTo are optional (null). */
    public WaitlistEntry addEntry(Patient patient, String professionalId, String specialty, LocalDate dateFrom,
                                  LocalDate dateTo) {
        WaitlistEntry entry = new WaitlistEntry(uow.nextId("W"), LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS),
                patient, professionals.apply(professionalId), specialties.apply(specialty), dateFrom, dateTo);
        assignInitialPriority(entry);
        entries.add(entry);
        uow.registerNew(entry);
        return entry;
    }

    /** New entries go to the back of the queue (first come, first served). */
    private void assignInitialPriority(WaitlistEntry entry) {
        entry.setPriority(getWaiting().size() + 1);
    }

    /** Adds an entry read from the database. */
    public void add(WaitlistEntry entry) {
        entries.add(entry);
    }

    /** The highest priority entry that wants the free slot, or null. */
    public WaitlistEntry findNextEligible(String availabilityId) {
        Availability slot = slots.apply(availabilityId);
        return slot == null ? null : getWaiting().stream().filter(e -> e.matches(slot)).findFirst().orElse(null);
    }

    /** Slots removed from the schedule no longer count as declined (their rows are deleted with them). */
    public void forgetSlots(Collection<Availability> removed) {
        for (Availability av : removed) {
            entries.forEach(e -> e.forgetSlot(av.getAvailabilityId()));
        }
    }

    /** Moves the entry to that position and shifts the others. */
    public void changePriority(WaitlistEntry entry, int newPriority) {
        List<WaitlistEntry> waiting = getWaiting();
        if (newPriority < 1 || newPriority > waiting.size()) {
            throw new BookingException("priority must be between 1 and " + waiting.size());
        }
        waiting.remove(entry);
        waiting.add(newPriority - 1, entry);
        renumber(waiting);
    }

    /** The entry has left the list (removed, or accepted and booked): closes the gap it leaves. */
    public void close(WaitlistEntry entry) {
        uow.registerDirty(entry);
        renumber(getWaiting());
    }

    private void renumber(List<WaitlistEntry> waiting) {
        for (int i = 0; i < waiting.size(); i++) {
            WaitlistEntry e = waiting.get(i);
            if (e.getPriority() != i + 1) {
                e.setPriority(i + 1);
                uow.registerDirty(e);
            }
        }
    }

    public WaitlistEntry findEntry(String entryId) {
        return entries.stream().filter(e -> e.getEntryId().equalsIgnoreCase(entryId)).findFirst().orElse(null);
    }

    /** Waiting entries by priority. */
    public List<WaitlistEntry> getWaiting() {
        return entries.stream().filter(WaitlistEntry::isWaiting)
                .sorted(Comparator.comparingInt(WaitlistEntry::getPriority))
                .collect(Collectors.toCollection(ArrayList::new));
    }
}
