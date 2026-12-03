package ats.controller;

import ats.catalog.ActivityLog;
import ats.catalog.UserRegistry;
import ats.domain.AccessDeniedException;
import ats.domain.AdministrativeStaff;
import ats.domain.PatientAccount;
import ats.domain.BookingException;
import ats.domain.Permission;
import ats.domain.UnitOfWork;
import ats.domain.User;

/** The logged-in user. Controllers check permissions here, and end each state change here with a log entry and a commit. */
public class Session {
    private final UserRegistry users;
    private final ActivityLog activityLog;
    private final UnitOfWork uow;
    private User user;

    public Session(UserRegistry users, ActivityLog activityLog, UnitOfWork uow) {
        this.users = users;
        this.activityLog = activityLog;
        this.uow = uow;
    }

    public void login(String userId) {
        User found = users.findById(userId);
        if (found == null) {
            throw new BookingException("unknown user " + userId);
        }
        user = found;
    }

    public void logout() {
        user = null;
    }

    public User getUser() {
        return user;
    }

    /** A denied attempt is logged too. */
    public void require(Permission p) {
        if (user == null || !user.can(p)) {
            deny(p.name(), null);
        }
    }

    /** A patient may act only on their own appointments. */
    void requireOwn(String patientId) {
        if (user instanceof PatientAccount && !user.getUserId().equalsIgnoreCase(patientId)) {
            deny("OTHER_PATIENT", null);
        }
    }

    /** The member of the administrative staff who is logged in, or null. */
    AdministrativeStaff getStaff() {
        return user instanceof AdministrativeStaff staff ? staff : null;
    }

    void deny(String action, String subjectId) {
        logAndCommit("ACCESS_DENIED " + action, subjectId, null);
        throw new AccessDeniedException("access denied");
    }

    /** Saves the registered changes and their activity in one transaction. */
    void logAndCommit(String action, String subjectId, String relatedId) {
        activityLog.record(user == null ? "-" : user.getUserId(), action, subjectId, relatedId);
        uow.commit();
    }
}
