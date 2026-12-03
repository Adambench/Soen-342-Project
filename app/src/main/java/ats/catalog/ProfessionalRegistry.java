package ats.catalog;

import ats.domain.Availability;
import ats.domain.HealthcareProfessional;
import ats.domain.Specialty;
import ats.domain.UnitOfWork;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ProfessionalRegistry {
    private final Map<String, HealthcareProfessional> professionals = new LinkedHashMap<>();
    private final UnitOfWork uow;

    public ProfessionalRegistry(UnitOfWork uow) {
        this.uow = uow;
    }

    public HealthcareProfessional findById(String professionalId) {
        return professionalId == null ? null : professionals.get(professionalId.trim().toUpperCase());
    }

    /** Both criteria are optional (null): by id, else by specialty name, else everyone. */
    public List<HealthcareProfessional> findProfessionals(String professionalId, String specialty) {
        List<HealthcareProfessional> result = new ArrayList<>();
        if (professionalId != null) {
            HealthcareProfessional hp = findById(professionalId);
            if (hp != null && (specialty == null || hasSpecialtyNamed(hp, specialty))) {
                result.add(hp);
            }
            return result;
        }
        for (HealthcareProfessional hp : professionals.values()) {
            if (specialty == null || hasSpecialtyNamed(hp, specialty)) {
                result.add(hp);
            }
        }
        return result;
    }

    public HealthcareProfessional findByName(String firstName, String lastName) {
        for (HealthcareProfessional hp : professionals.values()) {
            if (hp.getFirstName().equalsIgnoreCase(firstName) && hp.getLastName().equalsIgnoreCase(lastName)) {
                return hp;
            }
        }
        return null;
    }

    public HealthcareProfessional createProfessional(String firstName, String lastName, String title) {
        HealthcareProfessional hp = new HealthcareProfessional(uow.nextId("HP"), firstName, lastName, title);
        add(hp);
        uow.registerNew(hp);
        return hp;
    }

    public HealthcareProfessional findOrCreate(String firstName, String lastName, String title, Specialty specialty) {
        HealthcareProfessional hp = findByName(firstName, lastName);
        if (hp == null) {
            hp = createProfessional(firstName, lastName, title);
        }
        hp.addSpecialty(specialty);
        uow.registerDirty(hp);
        return hp;
    }

    public void add(HealthcareProfessional hp) {
        hp.numberSlotsWith(() -> uow.nextId("AV"));
        professionals.put(hp.getProfessionalId(), hp);
    }

    public List<HealthcareProfessional> getAll() {
        return new ArrayList<>(professionals.values());
    }

    /** Resolves an availabilityId, or null. */
    public Availability findAvailability(String availabilityId) {
        for (HealthcareProfessional hp : professionals.values()) {
            for (Availability av : hp.getAvailabilities()) {
                if (av.getAvailabilityId().equalsIgnoreCase(availabilityId)) {
                    return av;
                }
            }
        }
        return null;
    }

    private static boolean hasSpecialtyNamed(HealthcareProfessional hp, String name) {
        return hp.getSpecialties().stream().anyMatch(s -> s.getName().equalsIgnoreCase(name.trim()));
    }
}
