package ats.catalog;

import ats.domain.AdministrativeStaff;
import ats.domain.Patient;
import ats.domain.PatientAccount;
import ats.domain.Role;
import ats.domain.UnitOfWork;
import ats.domain.User;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Everyone who can log in: the staff kept here, the healthcare professionals, the external
 * physicians and the patients (who are not listed by getAll). */
public class UserRegistry {
    private final Map<String, AdministrativeStaff> staff = new LinkedHashMap<>();
    private final ProfessionalRegistry professionals;
    private final ExternalPhysicianRegistry externalPhysicians;
    private final PatientRegistry patients;
    private final UnitOfWork uow;

    public UserRegistry(ProfessionalRegistry professionals, ExternalPhysicianRegistry externalPhysicians,
                        PatientRegistry patients, UnitOfWork uow) {
        this.patients = patients;
        this.professionals = professionals;
        this.externalPhysicians = externalPhysicians;
        this.uow = uow;
    }

    public AdministrativeStaff createStaff(String name, Role role) {
        AdministrativeStaff s = new AdministrativeStaff(uow.nextId("ST"), name, role);
        add(s);
        uow.registerNew(s);
        return s;
    }

    public void add(AdministrativeStaff s) {
        staff.put(s.getUserId(), s);
    }

    public User findById(String userId) {
        AdministrativeStaff s = userId == null ? null : staff.get(userId.trim().toUpperCase());
        if (s != null) {
            return s;
        }
        User professional = professionals.findById(userId);
        if (professional == null) {
            professional = externalPhysicians.findById(userId);
        }
        if (professional != null || userId == null) {
            return professional;
        }
        Patient p = patients.findById(userId);
        return p == null ? null : new PatientAccount(p);
    }

    public List<User> getAll() {
        List<User> all = new ArrayList<>(staff.values());
        all.addAll(professionals.getAll());
        all.addAll(externalPhysicians.getAll());
        return all;
    }
}
