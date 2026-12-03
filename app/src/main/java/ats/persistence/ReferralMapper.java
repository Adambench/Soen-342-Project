package ats.persistence;

import ats.domain.ExternalPhysician;
import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.ReferralStatus;
import ats.domain.ReferringProfessional;
import ats.domain.Specialty;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

class ReferralMapper extends DataMapper<Referral> {
    ReferralMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "referral");
    }

    @Override
    Map<String, Object> toRow(Referral r) {
        return row("referral_id", r.getReferralId(), "patient_id", r.getPatient().getPatientId(),
                "referring_professional_id", r.getReferringProfessional().getReferrerId(),
                "requested_specialty", r.getRequestedSpecialty() == null ? null : r.getRequestedSpecialty().getName(),
                "requested_professional_id",
                r.getRequestedProfessional() == null ? null : r.getRequestedProfessional().getProfessionalId(),
                "referral_type", r.getReferralType(), "clinical_reason", r.getClinicalReason(),
                "priority", r.getPriority(), "status", r.getStatus());
    }

    /** An external physician has a healthcare_professional row too, but is loaded as an ExternalPhysician. */
    @Override
    Referral fromRow(ResultSet rs) throws SQLException {
        String issuerId = rs.getString("referring_professional_id");
        ReferringProfessional issuer = loaded.find(ExternalPhysician.class, issuerId);
        if (issuer == null) {
            issuer = loaded.get(HealthcareProfessional.class, issuerId);
        }
        Patient p = loaded.get(Patient.class, rs.getString("patient_id"));
        Referral r = new Referral(rs.getString("referral_id"), p, issuer,
                loaded.get(Specialty.class, rs.getString("requested_specialty")),
                loaded.get(HealthcareProfessional.class, rs.getString("requested_professional_id")),
                rs.getString("clinical_reason"), rs.getString("priority"));
        r.setReferralType(rs.getString("referral_type"));
        r.setStatus(ReferralStatus.valueOf(rs.getString("status")));
        p.addReferral(r);
        return r;
    }
}
