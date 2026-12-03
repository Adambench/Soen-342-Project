package ats.persistence;

import ats.domain.AdministrativeStaff;
import ats.domain.Appointment;
import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.domain.Specialty;
import ats.domain.WaitlistEntry;
import ats.domain.WaitlistStatus;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Map;

class WaitlistEntryMapper extends DataMapper<WaitlistEntry> {
    WaitlistEntryMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "waitlist_entry");
    }

    @Override
    Map<String, Object> toRow(WaitlistEntry e) {
        return row("entry_id", e.getEntryId(), "patient_id", e.getPatient().getPatientId(),
                "professional_id", e.getProfessional() == null ? null : e.getProfessional().getProfessionalId(),
                "specialty_name", e.getSpecialty() == null ? null : e.getSpecialty().getName(),
                "date_from", e.getDateFrom(), "date_to", e.getDateTo(), "requested_at", e.getRequestedAt(),
                "priority", e.getPriority(), "status", e.getStatus());
    }

    @Override
    WaitlistEntry fromRow(ResultSet rs) throws SQLException {
        String id = rs.getString("entry_id");
        WaitlistEntry e = new WaitlistEntry(id, LocalDateTime.parse(rs.getString("requested_at")),
                loaded.get(Patient.class, rs.getString("patient_id")),
                loaded.get(HealthcareProfessional.class, rs.getString("professional_id")),
                loaded.get(Specialty.class, rs.getString("specialty_name")),
                date(rs, "date_from"), date(rs, "date_to"));
        e.setPriority(rs.getInt("priority"));
        WaitlistStatus status = WaitlistStatus.valueOf(rs.getString("status"));
        if (status == WaitlistStatus.ACCEPTED) {
            e.markAccepted();
        } else if (status == WaitlistStatus.REMOVED) {
            e.markRemoved();
        }
        db.query("SELECT availability_id FROM waitlist_declined_slot WHERE entry_id = ?", r -> r.getString(1), id)
                .forEach(e::markDeclined);
        findLinks(AdministrativeStaff.class, "waitlist_manager", "entry_id", "staff_id", id).forEach(e::setManager);
        findLinks(Appointment.class, "waitlist_offered", "entry_id", "appointment_id", id).forEach(e::setOfferedAppointment);
        return e;
    }

    @Override
    void saveLinks(WaitlistEntry e) throws SQLException {
        if (e.getManager() != null) {
            db.execute("INSERT INTO waitlist_manager VALUES (?, ?)", e.getEntryId(), e.getManager().getUserId());
        }
        if (e.getOfferedAppointment() != null) {
            db.execute("INSERT INTO waitlist_offered VALUES (?, ?)", e.getEntryId(),
                    e.getOfferedAppointment().getAppointmentId());
        }
        for (String availabilityId : e.getDeclinedSlotIds()) {
            db.execute("INSERT INTO waitlist_declined_slot VALUES (?, ?)", e.getEntryId(), availabilityId);
        }
    }

    @Override
    void deleteLinks(WaitlistEntry e) throws SQLException {
        db.execute("DELETE FROM waitlist_manager WHERE entry_id = ?", e.getEntryId());
        db.execute("DELETE FROM waitlist_offered WHERE entry_id = ?", e.getEntryId());
        db.execute("DELETE FROM waitlist_declined_slot WHERE entry_id = ?", e.getEntryId());
    }
}
