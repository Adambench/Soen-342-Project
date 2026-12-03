package ats.persistence;

import ats.domain.AdministrativeStaff;
import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.Availability;
import ats.domain.ClinicLocation;
import ats.domain.HealthcareProfessional;
import ats.domain.MedicalService;
import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.Resource;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class AppointmentMapper extends DataMapper<Appointment> {
    AppointmentMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "appointment");
    }

    @Override
    Map<String, Object> toRow(Appointment a) {
        return row("appointment_id", a.getAppointmentId(), "patient_id", a.getPatient().getPatientId(),
                "professional_id", a.getProfessional().getProfessionalId(), "service_id", a.getService().getServiceId(),
                "location_id", a.getLocation().getLocationId(), "availability_id", a.getSlot().getAvailabilityId(),
                "referral_id", a.getReferral() == null ? null : a.getReferral().getReferralId(),
                "date", a.getDate(), "start_time", a.getStartTime(), "end_time", a.getEndTime(),
                "status", a.getStatus(), "arrival_time", a.getArrivalTime(),
                "additional_notes", a.getAdditionalNotes().isEmpty() ? null : a.getAdditionalNotes());
    }

    @Override
    Appointment fromRow(ResultSet rs) throws SQLException {
        String id = rs.getString("appointment_id");
        Appointment a = Appointment.restore(id, loaded.get(Patient.class, rs.getString("patient_id")),
                loaded.get(MedicalService.class, rs.getString("service_id")),
                loaded.get(HealthcareProfessional.class, rs.getString("professional_id")),
                loaded.get(ClinicLocation.class, rs.getString("location_id")),
                date(rs, "date"), time(rs, "start_time"), time(rs, "end_time"),
                loaded.get(Availability.class, rs.getString("availability_id")),
                loaded.get(Referral.class, rs.getString("referral_id")),
                AppointmentStatus.valueOf(rs.getString("status")), time(rs, "arrival_time"), rs.getString("additional_notes"),
                findLinks(Resource.class, "appointment_resource", "appointment_id", "resource_id", id));
        findLinks(AdministrativeStaff.class, "appointment_manager", "appointment_id", "staff_id", id)
                .forEach(a::setManager);
        return a;
    }

    @Override
    void saveLinks(Appointment a) throws SQLException {
        if (a.getManager() != null) {
            db.execute("INSERT INTO appointment_manager VALUES (?, ?)", a.getAppointmentId(), a.getManager().getUserId());
        }
        for (Resource r : a.getReservedResources()) {
            db.execute("INSERT INTO appointment_resource VALUES (?, ?)", a.getAppointmentId(), r.getResourceId());
        }
    }

    @Override
    void deleteLinks(Appointment a) throws SQLException {
        db.execute("DELETE FROM appointment_manager WHERE appointment_id = ?", a.getAppointmentId());
        db.execute("DELETE FROM appointment_resource WHERE appointment_id = ?", a.getAppointmentId());
    }
}
