package ats.persistence;

import ats.domain.Invoice;
import ats.domain.Medication;
import ats.domain.Prescription;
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
import ats.domain.Specialty;
import ats.domain.UnitOfWork;
import ats.domain.WaitlistEntry;

import java.sql.SQLException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Unit of Work (Fowler) over the data mappers. */
public class SqliteUnitOfWork implements UnitOfWork {
    private static final Pattern ID = Pattern.compile("([A-Z]+)(\\d{1,9})");
    private static final String USED_IDS = Stream.of("patient.patient_id", "healthcare_professional.professional_id",
                    "administrative_staff.staff_id", "availability.availability_id", "resource.resource_id",
                    "medical_service.service_id", "clinic_location.location_id", "consultation.consultation_id",
                    "waitlist_entry.entry_id", "appointment.appointment_id", "referral.referral_id",
                    "medication.medication_id", "prescription.prescription_id", "invoice.invoice_number",
                    "activity.subject_id", "activity.related_id")
            .map(c -> "SELECT " + c.substring(c.indexOf('.') + 1) + " FROM " + c.substring(0, c.indexOf('.')))
            .collect(Collectors.joining(" UNION ALL "));
    private final Database db;
    private final Map<Class<?>, DataMapper<?>> mappers = new LinkedHashMap<>();
    private final Map<String, Integer> sequences = new HashMap<>();
    private final Set<Object> created = new LinkedHashSet<>();
    private final Set<Object> changed = new LinkedHashSet<>();
    private final Set<Object> removed = new LinkedHashSet<>();
    private boolean failed;

    public SqliteUnitOfWork(Database db) {
        this.db = db;
        IdentityMap loaded = new IdentityMap();
        mappers.put(Specialty.class, new SpecialtyMapper(db, loaded));
        mappers.put(ClinicLocation.class, new ClinicLocationMapper(db, loaded));
        mappers.put(AdministrativeStaff.class, new AdministrativeStaffMapper(db, loaded));
        mappers.put(HealthcareProfessional.class, new ProfessionalMapper(db, loaded));
        mappers.put(ExternalPhysician.class, new ExternalPhysicianMapper(db, loaded));
        mappers.put(Availability.class, new AvailabilityMapper(db, loaded));
        mappers.put(Resource.class, new ResourceMapper(db, loaded));
        mappers.put(MedicalService.class, new MedicalServiceMapper(db, loaded));
        mappers.put(Patient.class, new PatientMapper(db, loaded));
        mappers.put(Referral.class, new ReferralMapper(db, loaded));
        mappers.put(Appointment.class, new AppointmentMapper(db, loaded));
        mappers.put(Consultation.class, new ConsultationMapper(db, loaded));
        mappers.put(Medication.class, new MedicationMapper(db, loaded));
        mappers.put(Prescription.class, new PrescriptionMapper(db, loaded));
        mappers.put(Invoice.class, new InvoiceMapper(db, loaded));
        mappers.put(WaitlistEntry.class, new WaitlistEntryMapper(db, loaded));
        mappers.put(Activity.class, new ActivityMapper(db, loaded));
        db.query(USED_IDS, rs -> rs.getString(1)).forEach(this::remember);
    }

    /** The data model has no counter table: ids continue after the highest one stored or named in the activity log. */
    private void remember(String id) {
        Matcher m = id == null ? null : ID.matcher(id);
        if (m != null && m.matches()) {
            sequences.merge(m.group(1), Integer.parseInt(m.group(2)), Math::max);
        }
    }

    /** Loads every object of a class. Call it in the order of the constructor: objects refer to classes loaded before. */
    public <T> List<T> loadAll(Class<T> type) {
        return mapperFor(type).findAll();
    }

    @Override
    public void registerNew(Object entity) {
        created.add(entity);
    }

    @Override
    public void registerDirty(Object entity) {
        if (!created.contains(entity)) {
            changed.add(entity);
        }
    }

    @Override
    public void registerRemoved(Object entity) {
        changed.remove(entity);
        if (!created.remove(entity)) {
            removed.add(entity);
        }
    }

    /** After a failure nothing more is saved: the objects in memory hold changes that the database refused. */
    @Override
    public void commit() {
        if (failed) {
            throw new PersistenceException("an earlier change could not be saved", null);
        }
        try {
            db.inTransaction(() -> {
                for (Object e : created) {
                    mapperOf(e).insert(e);
                }
                for (Object e : changed) {
                    mapperOf(e).update(e);
                }
                for (Object e : removed) {
                    mapperOf(e).delete(e);
                }
            });
        } catch (SQLException e) {
            failed = true;
            throw new PersistenceException("cannot save to the database: " + e.getMessage(), e);
        }
        created.clear();
        changed.clear();
        removed.clear();
    }

    @Override
    public String nextId(String prefix) {
        return prefix + sequences.merge(prefix, 1, Integer::sum);
    }

    @SuppressWarnings("unchecked")
    private <T> DataMapper<T> mapperFor(Class<T> type) {
        return (DataMapper<T>) mappers.get(type);
    }

    @SuppressWarnings("unchecked")
    private DataMapper<Object> mapperOf(Object entity) {
        return (DataMapper<Object>) mappers.get(entity.getClass());
    }
}
