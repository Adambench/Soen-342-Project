package ats.controller;

import ats.catalog.PatientRegistry;
import ats.catalog.ProfessionalRegistry;
import ats.catalog.SpecialtyCatalog;
import ats.domain.BookingException;
import ats.domain.ExternalPhysician;
import ats.domain.HealthcareProfessional;
import ats.domain.Patient;
import ats.domain.Permission;
import ats.domain.Referral;
import ats.domain.ReferralStatus;
import ats.domain.ReferringProfessional;
import ats.domain.Specialty;
import ats.domain.UnitOfWork;

import static ats.controller.Lookup.require;

/** UC13 Issue referral, UC14 Update referral status. */
public class ReferralController {
    private final PatientRegistry patients;
    private final ProfessionalRegistry professionals;
    private final SpecialtyCatalog specialties;
    private final Session session;
    private final UnitOfWork uow;
    private Patient currentPatient;

    public ReferralController(PatientRegistry patients, ProfessionalRegistry professionals,
                              SpecialtyCatalog specialties,
                              Session session, UnitOfWork uow) {
        this.patients = patients;
        this.professionals = professionals;
        this.specialties = specialties;
        this.session = session;
        this.uow = uow;
    }

    public Patient startReferral(String patientId) {
        session.require(Permission.ISSUE_REFERRAL);
        currentPatient = require(patients.findById(patientId), "unknown patient " + patientId);
        return currentPatient;
    }

    /** CO20. The referral is issued by the logged-in professional or external physician. */
    public Referral enterReferralDetails(String specialtyName, String clinicalReason, String priority) {
        return enterReferralDetails(specialtyName, null, clinicalReason, priority);
    }

    /** As above, for a referral that (also) names the requested professional. */
    public Referral enterReferralDetails(String specialtyName, String requestedProfessionalId,
                                         String clinicalReason, String priority) {
        session.require(Permission.ISSUE_REFERRAL);
        Patient p = require(currentPatient, "start the referral with a patient first");
        ReferringProfessional issuer = issuer();
        Specialty s = specialtyName == null ? null : offeredSpecialty(specialtyName);
        HealthcareProfessional requested = requestedProfessionalId == null ? null
                : require(professionals.findById(requestedProfessionalId), "unknown professional " + requestedProfessionalId);
        if (clinicalReason == null || clinicalReason.isBlank()) {
            throw new BookingException("clinical reason required");
        }
        Referral r = new Referral(uow.nextId("R"), p, issuer, s, requested, clinicalReason, priority);
        p.addReferral(r);
        uow.registerNew(r);
        session.logAndCommit("ISSUE_REFERRAL", r.getReferralId(), p.getPatientId());
        currentPatient = null;
        return r;
    }

    /** A specialty is offered at the clinic when at least one of its professionals has it. */
    private Specialty offeredSpecialty(String name) {
        Specialty s = require(specialties.findByName(name), "specialty not available");
        if (professionals.findProfessionals(null, s.getName()).isEmpty()) {
            throw new BookingException("specialty not available");
        }
        return s;
    }

    /** An external physician only updates the referrals they issued. */
    public Referral updateReferralStatus(String referralId, ReferralStatus status) {
        session.require(Permission.UPDATE_REFERRAL);
        Referral r = require(patients.findReferral(referralId), "unknown referral " + referralId);
        if (session.getUser() instanceof ExternalPhysician && r.getReferringProfessional() != session.getUser()) {
            session.deny("UPDATE_REFERRAL_STATUS", r.getReferralId());
        }
        r.setStatus(status);
        uow.registerDirty(r);
        session.logAndCommit("UPDATE_REFERRAL_STATUS " + status, r.getReferralId(), null);
        return r;
    }

    /** A staff account that was given a referring role is not a physician. */
    private ReferringProfessional issuer() {
        if (!(session.getUser() instanceof ReferringProfessional)) {
            session.deny("ISSUE_REFERRAL", null);
        }
        return (ReferringProfessional) session.getUser();
    }
}
