package ats.persistence;

import ats.domain.Availability;
import ats.domain.AvailabilityStatus;
import ats.domain.ClinicLocation;
import ats.domain.HealthcareProfessional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class AvailabilityMapper extends DataMapper<Availability> {
    private boolean removing; // update() also calls deleteLinks

    AvailabilityMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "availability");
    }

    @Override
    Map<String, Object> toRow(Availability av) {
        return row("availability_id", av.getAvailabilityId(), "professional_id", av.getProfessional().getProfessionalId(),
                "location_id", av.getLocation().getLocationId(), "date", av.getDate(),
                "start_time", av.getStartTime(), "end_time", av.getEndTime(), "status", av.getStatus());
    }

    /** A slot that goes away takes with it the record of who declined it. */
    @Override
    void deleteLinks(Availability av) throws SQLException {
        if (removing) {
            db.execute("DELETE FROM waitlist_declined_slot WHERE availability_id = ?", av.getAvailabilityId());
        }
    }

    @Override
    void delete(Availability av) throws SQLException {
        removing = true;
        try {
            super.delete(av);
        } finally {
            removing = false;
        }
    }

    @Override
    Availability fromRow(ResultSet rs) throws SQLException {
        Availability av = loaded.get(HealthcareProfessional.class, rs.getString("professional_id")).restoreAvailability(
                rs.getString("availability_id"), date(rs, "date"), time(rs, "start_time"), time(rs, "end_time"),
                loaded.get(ClinicLocation.class, rs.getString("location_id")));
        if (AvailabilityStatus.valueOf(rs.getString("status")) == AvailabilityStatus.BOOKED) {
            av.withdraw(); // undone when the appointment that occupies it is loaded
        }
        return av;
    }
}
