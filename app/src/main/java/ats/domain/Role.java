package ats.domain;

import java.util.EnumSet;
import java.util.Set;

import static ats.domain.Permission.*;

/** The permissions follow the actors of artifacts/iteration3/Use_Cases_Diagram_iteration3.png. */
public enum Role {
    ADMINISTRATIVE_STAFF(REGISTER_PATIENT, SEARCH_PATIENT, SEARCH_AVAILABILITY, MANAGE_AVAILABILITY,
            VIEW_APPOINTMENTS, BOOK_APPOINTMENT, MANAGE_APPOINTMENTS,
            EXPORT_CALENDAR, CLOSE_APPOINTMENT, MANAGE_WAITLIST, BILLING),
    HEALTHCARE_PROFESSIONAL(CLINICAL_ACCESS, PRESCRIBE, ISSUE_REFERRAL, UPDATE_REFERRAL, CLOSE_APPOINTMENT),
    EXTERNAL_PHYSICIAN(ISSUE_REFERRAL, UPDATE_REFERRAL),
    SYSTEM_ADMINISTRATOR(ADMINISTER_SYSTEM),
    /** Books, reschedules and cancels their own appointments only. */
    PATIENT(BOOK_APPOINTMENT);

    private final Set<Permission> permissions;

    Role(Permission first, Permission... rest) {
        this.permissions = EnumSet.of(first, rest);
    }

    public boolean allows(Permission p) {
        return permissions.contains(p);
    }
}
