package ats;

import ats.catalog.InvoiceRegistry;
import ats.catalog.MedicationCatalog;
import ats.controller.BillingController;
import ats.controller.PrescriptionController;
import ats.domain.Invoice;
import ats.domain.Medication;
import ats.domain.Prescription;
import ats.catalog.AppointmentRegistry;
import ats.catalog.ActivityLog;
import ats.catalog.ConsultationRegistry;
import ats.catalog.ExternalPhysicianRegistry;
import ats.catalog.LocationCatalog;
import ats.catalog.MedicalServiceCatalog;
import ats.catalog.PatientRegistry;
import ats.catalog.ProfessionalRegistry;
import ats.catalog.ResourceCatalog;
import ats.catalog.SpecialtyCatalog;
import ats.catalog.UserRegistry;
import ats.controller.AdministrationController;
import ats.controller.AppointmentController;
import ats.controller.AvailabilityController;
import ats.controller.BookingController;
import ats.controller.ExportController;
import ats.controller.ConsultationController;
import ats.controller.PatientController;
import ats.controller.ReferralController;
import ats.controller.Session;
import ats.controller.WaitlistController;
import ats.csv.AvailabilityCsvExporter;
import ats.csv.AvailabilityCsvImporter;
import ats.domain.Activity;
import ats.domain.AdministrativeStaff;
import ats.domain.Appointment;
import ats.domain.Availability;
import ats.domain.ClinicLocation;
import ats.domain.Consultation;
import ats.domain.ExternalPhysician;
import ats.domain.HealthcareProfessional;
import ats.domain.MedicalService;
import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.Resource;
import ats.domain.ResourceType;
import ats.domain.Role;
import ats.domain.SchedulingPolicy;
import ats.domain.Specialty;
import ats.domain.WaitingList;
import ats.domain.WaitlistEntry;
import ats.ical.ICal4jCalendarGateway;
import ats.persistence.Database;
import ats.persistence.SqliteUnitOfWork;

import java.time.Clock;
import java.util.List;

/** Wires the objects together, loads the database, and adds the reference data when the database is new. */
public class Clinic {
    public final PatientRegistry patients;
    public final ProfessionalRegistry professionals;
    public final SpecialtyCatalog specialties;
    public final MedicalServiceCatalog services;
    public final LocationCatalog locations;
    public final ResourceCatalog resources;
    public final ExternalPhysicianRegistry externalPhysicians;
    public final UserRegistry users;
    public final MedicationCatalog medications;
    public final InvoiceRegistry invoices;

    public final Session session;
    public final PatientController patientController;
    public final BookingController bookingController;
    public final AppointmentController appointmentController;
    public final AvailabilityController availabilityController;
    public final WaitlistController waitlistController;
    public final ConsultationController consultationController;
    public final PrescriptionController prescriptionController;
    public final BillingController billingController;
    public final ReferralController referralController;
    public final ExportController exportController;
    public final AdministrationController administrationController;

    private final SqliteUnitOfWork uow;
    private final AppointmentRegistry appointments;
    private final ConsultationRegistry consultations;
    private final WaitingList waitingList;
    private final ActivityLog activityLog;

    public Clinic(Database db, Clock clock) {
        uow = new SqliteUnitOfWork(db);
        patients = new PatientRegistry(uow);
        professionals = new ProfessionalRegistry(uow);
        specialties = new SpecialtyCatalog(uow);
        services = new MedicalServiceCatalog(uow);
        locations = new LocationCatalog(uow);
        resources = new ResourceCatalog(uow);
        externalPhysicians = new ExternalPhysicianRegistry(uow);
        users = new UserRegistry(professionals, externalPhysicians, patients, uow);
        medications = new MedicationCatalog(uow);
        invoices = new InvoiceRegistry();
        consultations = new ConsultationRegistry(uow);
        appointments = new AppointmentRegistry();
        waitingList = new WaitingList(uow, clock, professionals::findById, specialties::findByName,
                professionals::findAvailability);
        activityLog = new ActivityLog(uow, clock);

        load();
        if (users.getAll().isEmpty()) {
            addReferenceData();
        }
        if (medications.getAll().isEmpty()) {
            addMedications();
        }

        SchedulingPolicy policy = new SchedulingPolicy();
        session = new Session(users, activityLog, uow);
        patientController = new PatientController(patients, session);
        bookingController = new BookingController(patients, appointments, professionals, services, locations, policy, session, uow);
        appointmentController = new AppointmentController(patients, consultations, policy, session, uow, clock);
        availabilityController = new AvailabilityController(professionals, locations,
                new AvailabilityCsvImporter(professionals, specialties, locations, uow),
                new AvailabilityCsvExporter(professionals), session, uow);
        waitlistController = new WaitlistController(patients, professionals, waitingList, session, uow, clock);
        consultationController = new ConsultationController(patients, appointments, consultations, policy, session, uow);
        prescriptionController = new PrescriptionController(consultations, medications, session, uow, clock);
        billingController = new BillingController(patients, invoices, session, uow, clock);
        referralController = new ReferralController(patients, professionals, specialties, session, uow);
        exportController = new ExportController(appointments, patients, professionals, specialties,
                new ICal4jCalendarGateway(clock.getZone()), session, clock);
        administrationController = new AdministrationController(professionals, specialties, locations, services, resources,
                users, externalPhysicians, waitingList, activityLog, session, uow, clock);
    }

    /** The order matters: an object is loaded after the objects it refers to. */
    private void load() {
        uow.loadAll(Specialty.class).forEach(specialties::add);
        uow.loadAll(ClinicLocation.class).forEach(locations::add);
        uow.loadAll(AdministrativeStaff.class).forEach(users::add);
        uow.loadAll(HealthcareProfessional.class).forEach(professionals::add);
        uow.loadAll(ExternalPhysician.class).forEach(externalPhysicians::add);
        uow.loadAll(Availability.class);  // joins its professional
        uow.loadAll(Resource.class).forEach(resources::add);
        uow.loadAll(MedicalService.class).forEach(services::add);
        uow.loadAll(Patient.class).forEach(patients::add);
        uow.loadAll(Referral.class);      // joins its patient
        uow.loadAll(Appointment.class).forEach(appointments::add); // joins its patient, slot and resources
        uow.loadAll(Consultation.class).stream().filter(c -> !c.isEnded()).forEach(consultations::add);
        uow.loadAll(Medication.class).forEach(medications::add);
        uow.loadAll(Prescription.class);  // joins its consultation
        uow.loadAll(Invoice.class).forEach(invoices::add); // joins its appointment
        uow.loadAll(WaitlistEntry.class).forEach(waitingList::add);
        uow.loadAll(Activity.class).forEach(activityLog::add);
    }

    /** The predefined medications of the MedicationCatalog. */
    private void addMedications() {
        List.of("Acetaminophen", "Ibuprofen", "Amoxicillin", "Atorvastatin", "Metformin", "Salbutamol")
                .forEach(medications::createMedication);
        uow.commit();
    }

    private void addReferenceData() {
        users.createStaff("Reception", Role.ADMINISTRATIVE_STAFF);
        users.createStaff("System administrator", Role.SYSTEM_ADMINISTRATOR);

        locations.createLocation("Clinique Centre-Ville", "1000 rue Sainte-Catherine O, Montreal");
        locations.createLocation("Clinique Rosemont", "2500 boul. Rosemont, Montreal");

        Resource ecg = resources.createResource("ECG machine", ResourceType.EQUIPMENT);
        Resource procedureRoom = resources.createResource("Procedure room", ResourceType.ROOM);
        Resource xray = resources.createResource("X-ray room", ResourceType.ROOM);
        Resource nurse = resources.createResource("Assisting nurse", ResourceType.ROLE);

        services.createService("General consultation", false, true, specialties.findOrCreate("Family Medicine"));
        services.createService("Primary care assessment", false, true, specialties.findOrCreate("Primary Care"));
        services.createService("Cardiology consultation", true, true, specialties.findOrCreate("Cardiology"))
                .setRequiredResources(List.of(ecg, nurse));
        services.createService("Dermatology consultation", true, false, specialties.findOrCreate("Dermatology"))
                .setRequiredResources(List.of(procedureRoom));
        services.createService("Orthopedic evaluation", true, true, specialties.findOrCreate("Orthopedics"))
                .setRequiredResources(List.of(xray, nurse));
        uow.commit();
    }
}
