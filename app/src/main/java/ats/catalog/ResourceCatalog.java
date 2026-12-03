package ats.catalog;

import ats.domain.BookingException;
import ats.domain.Resource;
import ats.domain.ResourceType;
import ats.domain.UnitOfWork;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The predefined rooms, equipment and roles of the clinic. */
public class ResourceCatalog {
    private final Map<String, Resource> resources = new LinkedHashMap<>();
    private final UnitOfWork uow;

    public ResourceCatalog(UnitOfWork uow) {
        this.uow = uow;
    }

    public Resource createResource(String name, ResourceType type) {
        if (getAll().stream().anyMatch(r -> r.getName().equalsIgnoreCase(name))) {
            throw new BookingException("resource already exists");
        }
        Resource r = new Resource(uow.nextId("RES"), name, type);
        add(r);
        uow.registerNew(r);
        return r;
    }

    /** Refused while an appointment still to come reserves it. */
    public void removeResource(Resource r, LocalDate today) {
        if (r.isReservedFrom(today)) {
            throw new BookingException("resource in use");
        }
        r.retire();
        resources.remove(r.getResourceId());
        uow.registerRemoved(r);
    }

    public Resource findById(String resourceId) {
        return resourceId == null ? null : resources.get(resourceId.trim().toUpperCase());
    }

    public void add(Resource r) {
        resources.put(r.getResourceId(), r);
    }

    public List<Resource> getAll() {
        return new ArrayList<>(resources.values());
    }
}
