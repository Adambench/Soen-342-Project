package ats.controller;

import ats.catalog.ActivityLog;
import ats.catalog.ExternalPhysicianRegistry;
import ats.domain.Availability;
import ats.domain.ExternalPhysician;
import ats.domain.WaitingList;
import ats.domain.WorkingHours;
import ats.catalog.LocationCatalog;
import ats.catalog.MedicalServiceCatalog;
import ats.catalog.ProfessionalRegistry;
import ats.catalog.ResourceCatalog;
import ats.catalog.SpecialtyCatalog;
import ats.catalog.UserRegistry;
import ats.domain.Activity;
import ats.domain.AdministrativeStaff;
import ats.domain.BookingException;
import ats.domain.ClinicLocation;
import ats.domain.HealthcareProfessional;
import ats.domain.MedicalService;
import ats.domain.PatientAccount;
import ats.domain.Permission;
import ats.domain.Resource;
import ats.domain.ResourceType;
import ats.domain.Role;
import ats.domain.Specialty;
import ats.domain.UnitOfWork;
import ats.domain.User;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import static ats.controller.Lookup.require;

/** UC17 Manage professionals, UC18 Manage user roles and access, UC19 View activity log, Manage resources. */
public class AdministrationController {
    private final ProfessionalRegistry professionals;
    private final SpecialtyCatalog specialties;
    private final LocationCatalog locations;
    private final MedicalServiceCatalog services;
    private final ResourceCatalog resources;
    private final UserRegistry users;
    private final ExternalPhysicianRegistry externalPhysicians;
    private final WaitingList waitingList;
    private final ActivityLog activityLog;
    private final Session session;
    private final UnitOfWork uow;
    private final Clock clock;

    public AdministrationController(ProfessionalRegistry professionals, SpecialtyCatalog specialties, LocationCatalog locations,
                                    MedicalServiceCatalog services, ResourceCatalog resources, UserRegistry users,
                                    ExternalPhysicianRegistry externalPhysicians, WaitingList waitingList,
                                    ActivityLog activityLog, Session session, UnitOfWork uow, Clock clock) {
        this.externalPhysicians = externalPhysicians;
        this.waitingList = waitingList;
        this.professionals = professionals;
        this.specialties = specialties;
        this.locations = locations;
        this.services = services;
        this.resources = resources;
        this.users = users;
        this.activityLog = activityLog;
        this.session = session;
        this.uow = uow;
        this.clock = clock;
    }

    /** CO27. The working hours (null: none yet) become the professional's availabilities. */
    public HealthcareProfessional addProfessional(String firstName, String lastName, String title, String professionalInfo,
                                                  List<String> specialtyNames, List<String> locationIds,
                                                  WorkingHours workingHours) {
        session.require(Permission.ADMINISTER_SYSTEM);
        List<Specialty> hpSpecialties = findSpecialties(specialtyNames);
        List<ClinicLocation> hpLocations = findLocations(locationIds);
        if (professionals.findByName(firstName, lastName) != null) {
            throw new BookingException("a professional with this name already exists");
        }
        validate(workingHours, hpLocations);
        HealthcareProfessional hp = professionals.createProfessional(firstName, lastName, title);
        hp.setProfessionalInfo(professionalInfo);
        hpSpecialties.forEach(hp::addSpecialty);
        hpLocations.forEach(hp::addLocation);
        addSlots(hp, workingHours);
        session.logAndCommit("ADD_PROFESSIONAL", hp.getProfessionalId(), null);
        return hp;
    }

    /**
     * CO28. Refused when a booked or confirmed appointment would no longer fit. New working hours (null: unchanged)
     * replace the free slots of their date range.
     */
    public HealthcareProfessional updateProfessional(String professionalId, String firstName, String lastName, String title,
                                                     String professionalInfo, List<String> specialtyNames,
                                                     List<String> locationIds, WorkingHours workingHours) {
        session.require(Permission.ADMINISTER_SYSTEM);
        HealthcareProfessional hp = require(professionals.findById(professionalId), "unknown professional " + professionalId);
        HealthcareProfessional sameName = professionals.findByName(firstName, lastName);
        if (sameName != null && sameName != hp) {
            throw new BookingException("a professional with this name already exists");
        }
        List<Specialty> hpSpecialties = findSpecialties(specialtyNames);
        List<ClinicLocation> hpLocations = findLocations(locationIds);
        validate(workingHours, hpLocations);
        // both checks come before either change, so that a refusal changes nothing
        if (workingHours != null) {
            hp.checkHours(workingHours);
        }
        takeOut(hp, hp.updatePractice(hpSpecialties, hpLocations));
        if (workingHours != null) {
            takeOut(hp, hp.restrictHours(workingHours));
            addSlots(hp, workingHours);
        }
        hp.rename(firstName, lastName, title);
        hp.setProfessionalInfo(professionalInfo);
        uow.registerDirty(hp);
        session.logAndCommit("UPDATE_PROFESSIONAL", hp.getProfessionalId(), null);
        return hp;
    }

    private void validate(WorkingHours hours, List<ClinicLocation> hpLocations) {
        if (hours == null) {
            return;
        }
        if (hours.from().isAfter(hours.to()) || !hours.start().isBefore(hours.end()) || hours.slotMinutes() <= 0) {
            throw new BookingException("invalid date or time range");
        }
        if (!hpLocations.contains(require(locations.findById(hours.locationId()), "unknown location " + hours.locationId()))) {
            throw new BookingException("the working hours are at a location the professional does not practise at");
        }
    }

    private void addSlots(HealthcareProfessional hp, WorkingHours hours) {
        if (hours != null) {
            AvailabilityController.generate(hp, locations.findById(hours.locationId()),
                    hours.from().datesUntil(hours.to().plusDays(1))
                            .filter(d -> hours.days().contains(d.getDayOfWeek())).collect(Collectors.toList()),
                    hours.start(), hours.end(), hours.slotMinutes(), uow, new ArrayList<>(), new ArrayList<>());
        }
    }

    /** Saves what became of the slots that left the schedule: deleted, or withdrawn. */
    private void takeOut(HealthcareProfessional hp, List<Availability> slots) {
        List<Availability> deleted = slots.stream().filter(av -> !hp.getAvailabilities().contains(av))
                .collect(Collectors.toList());
        waitingList.forgetSlots(deleted);
        for (Availability av : slots) {
            if (deleted.contains(av)) {
                uow.registerRemoved(av);
            } else {
                uow.registerDirty(av);
            }
        }
    }

    public AdministrativeStaff addStaff(String name, Role role) {
        session.require(Permission.ADMINISTER_SYSTEM);
        refuseExternalRole(role);
        AdministrativeStaff staff = users.createStaff(name, role);
        session.logAndCommit("ADD_STAFF " + role, staff.getUserId(), null);
        return staff;
    }

    /** An external physician can then log in to issue referrals and update their status. */
    public ExternalPhysician addExternalPhysician(String name) {
        session.require(Permission.ADMINISTER_SYSTEM);
        ExternalPhysician ep = externalPhysicians.createPhysician(name);
        session.logAndCommit("ADD_EXTERNAL_PHYSICIAN", ep.getReferrerId(), null);
        return ep;
    }

    /** CO29. The last system administrator keeps that role, otherwise nobody could assign roles any more. */
    public User assignRole(String userId, Role role) {
        session.require(Permission.ADMINISTER_SYSTEM);
        User user = require(users.findById(userId), "unknown user " + userId);
        refuseExternalRole(role);
        if (user instanceof PatientAccount) {
            throw new BookingException("a patient keeps that role");
        }
        if (user instanceof ExternalPhysician) {
            throw new BookingException("an external physician keeps that role");
        }
        boolean lastAdministrator = user.getRole() == Role.SYSTEM_ADMINISTRATOR
                && users.getAll().stream().filter(u -> u.getRole() == Role.SYSTEM_ADMINISTRATOR).count() == 1;
        if (lastAdministrator && role != Role.SYSTEM_ADMINISTRATOR) {
            throw new BookingException("the last system administrator must keep the role");
        }
        user.setRole(role);
        uow.registerDirty(user);
        session.logAndCommit("ASSIGN_ROLE " + role, user.getUserId(), null);
        return user;
    }

    private static void refuseExternalRole(Role role) {
        if (role == Role.PATIENT) {
            throw new BookingException("a patient logs in with their patient id; the role cannot be given");
        }
        if (role == Role.EXTERNAL_PHYSICIAN) {
            throw new BookingException("add an external physician instead of giving that role");
        }
    }

    public List<User> listUsers() {
        session.require(Permission.ADMINISTER_SYSTEM);
        return users.getAll();
    }

    /** CO30. Either date may be null. */
    public List<Activity> viewActivityLog(LocalDate fromDate, LocalDate toDate) {
        session.require(Permission.ADMINISTER_SYSTEM);
        return activityLog.getActivities(fromDate, toDate);
    }

    public Resource addResource(String name, ResourceType type) {
        session.require(Permission.ADMINISTER_SYSTEM);
        Resource r = resources.createResource(name, type);
        session.logAndCommit("ADD_RESOURCE", r.getResourceId(), null);
        return r;
    }

    /** Applies to new bookings; appointments already booked keep the resources they reserved. */
    public MedicalService setRequiredResources(String serviceId, List<String> resourceIds) {
        session.require(Permission.ADMINISTER_SYSTEM);
        MedicalService ms = require(services.findById(serviceId), "unknown service or resource");
        ms.setRequiredResources(resourceIds.stream()
                .map(id -> require(resources.findById(id), "unknown service or resource")).collect(Collectors.toList()));
        uow.registerDirty(ms);
        session.logAndCommit("SET_REQUIRED_RESOURCES " + String.join(",", resourceIds), ms.getServiceId(), null);
        return ms;
    }

    /** Services that required the resource no longer do. */
    public void removeResource(String resourceId) {
        session.require(Permission.ADMINISTER_SYSTEM);
        Resource r = require(resources.findById(resourceId), "unknown resource " + resourceId);
        resources.removeResource(r, LocalDate.now(clock));
        for (MedicalService ms : services.getAll()) {
            if (ms.getRequiredResources().contains(r)) {
                ms.setRequiredResources(ms.getRequiredResources().stream().filter(x -> x != r).collect(Collectors.toList()));
                uow.registerDirty(ms);
            }
        }
        session.logAndCommit("REMOVE_RESOURCE", r.getResourceId(), null);
    }

    /** Needed when a CSV import brings in a specialty that has no service yet. */
    public MedicalService addMedicalService(String name, String specialtyName, boolean requiresReferral, boolean coveredByRAMQ) {
        session.require(Permission.ADMINISTER_SYSTEM);
        MedicalService ms = services.createService(name, requiresReferral, coveredByRAMQ, specialties.findOrCreate(specialtyName));
        session.logAndCommit("ADD_MEDICAL_SERVICE", ms.getServiceId(), null);
        return ms;
    }

    private List<Specialty> findSpecialties(List<String> names) {
        return names.stream().map(n -> require(specialties.findByName(n), "unknown specialty " + n)).collect(Collectors.toList());
    }

    private List<ClinicLocation> findLocations(List<String> ids) {
        return ids.stream().map(id -> require(locations.findById(id), "unknown location " + id)).collect(Collectors.toList());
    }
}
