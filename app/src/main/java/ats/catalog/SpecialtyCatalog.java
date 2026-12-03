package ats.catalog;

import ats.domain.Specialty;
import ats.domain.UnitOfWork;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

public class SpecialtyCatalog {
    private final Map<String, Specialty> specialties = new LinkedHashMap<>();

    private final UnitOfWork uow;

    public SpecialtyCatalog(UnitOfWork uow) {
        this.uow = uow;
    }

    public Specialty findOrCreate(String name) {
        Specialty s = findByName(name);
        if (s == null) {
            s = new Specialty(name.trim());
            add(s);
            uow.registerNew(s);
        }
        return s;
    }

    public void add(Specialty s) {
        specialties.put(s.getName().toLowerCase(Locale.ROOT), s);
    }

    public Specialty findByName(String name) {
        return name == null ? null : specialties.get(name.trim().toLowerCase(Locale.ROOT));
    }

    public Collection<Specialty> getAll() {
        return specialties.values();
    }
}
