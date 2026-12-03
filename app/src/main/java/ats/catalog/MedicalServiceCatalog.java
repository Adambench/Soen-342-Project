package ats.catalog;

import ats.domain.MedicalService;
import ats.domain.Specialty;
import ats.domain.UnitOfWork;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

public class MedicalServiceCatalog {
    private final Map<String, MedicalService> services = new LinkedHashMap<>();

    private final UnitOfWork uow;

    public MedicalServiceCatalog(UnitOfWork uow) {
        this.uow = uow;
    }

    public MedicalService createService(String name, boolean requiresReferral, boolean coveredByRAMQ, Specialty specialty) {
        MedicalService ms = new MedicalService(uow.nextId("S"), name, requiresReferral, coveredByRAMQ, specialty);
        add(ms);
        uow.registerNew(ms);
        return ms;
    }

    public MedicalService findById(String serviceId) {
        return serviceId == null ? null : services.get(serviceId.trim().toUpperCase());
    }

    public void add(MedicalService ms) {
        services.put(ms.getServiceId(), ms);
    }

    public Collection<MedicalService> getAll() {
        return services.values();
    }
}
