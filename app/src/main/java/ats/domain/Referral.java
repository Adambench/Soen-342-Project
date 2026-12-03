package ats.domain;

/** A consultation request. It always has a referring professional and a requested specialty and/or professional. */
public class Referral {
    private final String referralId;
    private final Patient patient;
    private final ReferringProfessional referringProfessional;
    private final Specialty requestedSpecialty;                 // 0..1
    private final HealthcareProfessional requestedProfessional; // 0..1
    private final String clinicalReason;
    private final String priority;
    private String referralType; // what the export by type of referral filters on
    private ReferralStatus status = ReferralStatus.OPEN;

    public Referral(String referralId, Patient patient, ReferringProfessional referringProfessional,
                    Specialty requestedSpecialty, HealthcareProfessional requestedProfessional,
                    String clinicalReason, String priority) {
        if (referringProfessional == null) {
            throw new BookingException("a referral must identify a referring professional");
        }
        if (requestedSpecialty == null && requestedProfessional == null) {
            throw new BookingException("a referral must identify a requested specialty or professional");
        }
        this.referralId = referralId;
        this.patient = patient;
        this.referringProfessional = referringProfessional;
        this.requestedSpecialty = requestedSpecialty;
        this.requestedProfessional = requestedProfessional;
        this.clinicalReason = clinicalReason;
        this.priority = priority;
        this.referralType = requestedSpecialty != null ? requestedSpecialty.getName()
                : requestedProfessional.getSpecialties().stream().map(Specialty::getName).findFirst().orElse("");
    }

    public boolean isOpen() {
        return status == ReferralStatus.OPEN;
    }

    /** Open, and names this professional or requests one of this professional's specialties (CO6). */
    public boolean matches(HealthcareProfessional hp) {
        return isOpen() && (requestedProfessional == hp
                || (requestedSpecialty != null && hp.hasSpecialty(requestedSpecialty)));
    }

    public String getReferralId() { return referralId; }
    public String getReferralType() { return referralType; }
    public void setReferralType(String referralType) { this.referralType = referralType; }
    public String getClinicalReason() { return clinicalReason; }
    public String getPriority() { return priority; }
    public ReferralStatus getStatus() { return status; }
    public void setStatus(ReferralStatus status) { this.status = status; }
    public Patient getPatient() { return patient; }
    public ReferringProfessional getReferringProfessional() { return referringProfessional; }
    public Specialty getRequestedSpecialty() { return requestedSpecialty; }
    public HealthcareProfessional getRequestedProfessional() { return requestedProfessional; }

    /** Leaves out the clinical reason, which only users with clinical access may read. */
    @Override
    public String toString() {
        String requested = requestedSpecialty == null ? "" : requestedSpecialty.getName();
        if (requestedProfessional != null) {
            requested += (requested.isEmpty() ? "" : ", ") + requestedProfessional.getFullName();
        }
        return String.format("%s: %s, referred by %s, priority %s, %s", referralId, requested,
                referringProfessional.getFullName(), priority, status);
    }
}
