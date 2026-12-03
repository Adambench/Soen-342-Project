package ats.catalog;

import ats.domain.Appointment;
import ats.domain.BookingException;
import ats.domain.ClinicalRecord;
import ats.domain.Patient;
import ats.domain.Referral;
import ats.domain.UnitOfWork;

import java.time.LocalDate;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** Patients, and through them their appointments and referrals. */
public class PatientRegistry {
    private final Map<String, Patient> patients = new LinkedHashMap<>();
    private final UnitOfWork uow;

    public PatientRegistry(UnitOfWork uow) {
        this.uow = uow;
    }

    /** CO1. insuranceNumber is the RAMQ number, null when the patient has none. */
    public Patient createPatient(String firstName, String lastName, LocalDate dateOfBirth,
                                 String phoneNumber, String insuranceNumber) {
        if (firstName == null || firstName.isBlank() || lastName == null || lastName.isBlank()
                || dateOfBirth == null || phoneNumber == null || phoneNumber.isBlank()) {
            throw new BookingException("first name, last name, date of birth and phone number are required");
        }
        String ramq = insuranceNumber == null || insuranceNumber.isBlank() ? null : insuranceNumber.trim().toUpperCase();
        if (ramq != null) {
            for (Patient p : patients.values()) {
                if (ramq.equals(p.getInsuranceNumber())) {
                    throw new BookingException("a patient with insurance number " + ramq + " already exists (" + p.getPatientId() + ")");
                }
            }
        }
        String id = uow.nextId("P");
        Patient p = new Patient(id, firstName.trim(), lastName.trim(), dateOfBirth, phoneNumber.trim(), ramq,
                ramq == null ? null : "RAMQ", ClinicalRecord.of(id));
        add(p);
        uow.registerNew(p);
        return p;
    }

    public void add(Patient p) {
        patients.put(p.getPatientId(), p);
    }

    public Patient findById(String patientId) {
        return patientId == null ? null : patients.get(patientId.trim().toUpperCase());
    }

    public List<Patient> search(String criteria) {
        return patients.values().stream().filter(p -> p.matches(criteria)).collect(Collectors.toList());
    }

    public Collection<Patient> getAll() {
        return patients.values();
    }

    /** Every appointment by date and time. */
    public List<Appointment> getAppointments() {
        return patients.values().stream().flatMap(p -> p.getAppointments().stream())
                .sorted(Comparator.comparing(Appointment::getDate).thenComparing(Appointment::getStartTime))
                .collect(Collectors.toList());
    }

    public Appointment findAppointment(String appointmentId) {
        return getAppointments().stream().filter(a -> a.getAppointmentId().equalsIgnoreCase(appointmentId))
                .findFirst().orElse(null);
    }

    public Referral findReferral(String referralId) {
        return patients.values().stream().map(p -> p.getReferral(referralId)).filter(r -> r != null)
                .findFirst().orElse(null);
    }
}
