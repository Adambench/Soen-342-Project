package ats.controller;

import ats.catalog.PatientRegistry;
import ats.domain.Patient;
import ats.domain.Permission;

import java.time.LocalDate;
import java.util.List;

/** UC1 Register patient, UC2 Search patient. */
public class PatientController {
    private final PatientRegistry patients;
    private final Session session;

    public PatientController(PatientRegistry patients, Session session) {
        this.patients = patients;
        this.session = session;
    }

    public Patient registerPatient(String firstName, String lastName, LocalDate dateOfBirth,
                                   String phoneNumber, String insuranceNumber) {
        session.require(Permission.REGISTER_PATIENT);
        Patient p = patients.createPatient(firstName, lastName, dateOfBirth, phoneNumber, insuranceNumber);
        session.logAndCommit("REGISTER_PATIENT", p.getPatientId(), null);
        return p;
    }

    public List<Patient> searchPatient(String criteria) {
        session.require(Permission.SEARCH_PATIENT);
        return patients.search(criteria);
    }
}
