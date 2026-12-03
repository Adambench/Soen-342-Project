package ats.domain;

/** Whoever can issue a referral: a HealthcareProfessional of the clinic or an ExternalPhysician. */
public interface ReferringProfessional {
    String getReferrerId();

    String getFullName();
}
