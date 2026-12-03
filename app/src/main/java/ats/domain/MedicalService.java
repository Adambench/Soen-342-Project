package ats.domain;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.stream.Collectors;

public class MedicalService {
    private final String serviceId;
    private final String name;
    private final boolean requiresReferral;
    private final boolean coveredByRAMQ;
    private final Specialty specialty;
    private final Set<Resource> requiredResources = new LinkedHashSet<>();

    public MedicalService(String serviceId, String name, boolean requiresReferral, boolean coveredByRAMQ, Specialty specialty) {
        this.serviceId = serviceId;
        this.name = name;
        this.requiresReferral = requiresReferral;
        this.coveredByRAMQ = coveredByRAMQ;
        this.specialty = specialty;
    }

    public void setRequiredResources(Collection<Resource> resources) {
        requiredResources.clear();
        requiredResources.addAll(resources);
    }

    /** The first required resource that is taken at that time, or null when all are free. */
    public Resource findUnavailableResource(Availability slot, Appointment except) {
        for (Resource r : requiredResources) {
            if (!r.isFree(slot.getDate(), slot.getStartTime(), slot.getEndTime(), except)) {
                return r;
            }
        }
        return null;
    }

    public String getServiceId() { return serviceId; }
    public String getName() { return name; }
    public boolean isRequiresReferral() { return requiresReferral; }
    public boolean isCoveredByRAMQ() { return coveredByRAMQ; }
    public Specialty getSpecialty() { return specialty; }
    public Set<Resource> getRequiredResources() { return Collections.unmodifiableSet(requiredResources); }

    @Override
    public String toString() {
        String needs = requiredResources.stream().map(Resource::getName).collect(Collectors.joining(", "));
        return serviceId + " " + name + " (" + specialty + (requiresReferral ? ", referral required" : "")
                + (coveredByRAMQ ? "" : ", not covered by RAMQ") + (needs.isEmpty() ? "" : ", needs " + needs) + ")";
    }
}
