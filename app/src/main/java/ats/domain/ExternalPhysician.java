package ats.domain;

/** A referring physician who does not offer services in the clinic. Logs in to issue and update referrals. */
public class ExternalPhysician extends User implements ReferringProfessional {
    private final String name;

    public ExternalPhysician(String physicianId, String name) {
        super(physicianId, Role.EXTERNAL_PHYSICIAN);
        this.name = name;
    }

    @Override
    public String getReferrerId() { return getUserId(); }

    @Override
    public String getFullName() { return name; }

    @Override
    public String toString() {
        return getUserId() + " " + name + " (external)";
    }
}
