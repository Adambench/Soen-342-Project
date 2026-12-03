package ats.domain;

import java.util.List;

/** The requested slot is taken; carries the next slots that meet every constraint, earliest first. */
public class SlotUnavailableException extends BookingException {
    private static final long serialVersionUID = 1L;

    private final transient List<Availability> proposedSlots;

    public SlotUnavailableException(List<Availability> proposedSlots) {
        super("slot unavailable");
        this.proposedSlots = proposedSlots;
    }

    public List<Availability> getProposedSlots() {
        return proposedSlots;
    }
}
