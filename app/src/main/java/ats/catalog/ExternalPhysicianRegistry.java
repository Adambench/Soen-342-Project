package ats.catalog;

import ats.domain.ExternalPhysician;
import ats.domain.UnitOfWork;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public class ExternalPhysicianRegistry {
    private final Map<String, ExternalPhysician> physicians = new LinkedHashMap<>();
    private final UnitOfWork uow;

    public ExternalPhysicianRegistry(UnitOfWork uow) {
        this.uow = uow;
    }

    public ExternalPhysician createPhysician(String name) {
        ExternalPhysician ep = new ExternalPhysician(uow.nextId("EP"), name);
        add(ep);
        uow.registerNew(ep);
        return ep;
    }

    public void add(ExternalPhysician ep) {
        physicians.put(ep.getReferrerId(), ep);
    }

    public ExternalPhysician findById(String physicianId) {
        return physicianId == null ? null : physicians.get(physicianId.trim().toUpperCase());
    }

    public Collection<ExternalPhysician> getAll() {
        return physicians.values();
    }
}
