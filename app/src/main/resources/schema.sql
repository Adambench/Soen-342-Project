-- artifacts/iteration3/system_data_model.png: only the columns marked [0..1] there are nullable.
-- Dates are stored as YYYY-MM-DD and times as HH:MM (ISO text).
CREATE TABLE IF NOT EXISTS specialty (
    name TEXT NOT NULL PRIMARY KEY
);
CREATE TABLE IF NOT EXISTS clinic_location (
    location_id TEXT NOT NULL PRIMARY KEY,
    name        TEXT NOT NULL,
    address     TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS healthcare_professional (
    professional_id   TEXT NOT NULL PRIMARY KEY,
    first_name        TEXT NOT NULL,
    last_name         TEXT NOT NULL,
    title             TEXT NOT NULL,
    professional_info TEXT
);
CREATE TABLE IF NOT EXISTS professional_specialty (
    professional_id TEXT NOT NULL REFERENCES healthcare_professional,
    specialty_name  TEXT NOT NULL REFERENCES specialty,
    PRIMARY KEY (professional_id, specialty_name)
);
CREATE TABLE IF NOT EXISTS professional_location (
    professional_id TEXT NOT NULL REFERENCES healthcare_professional,
    location_id     TEXT NOT NULL REFERENCES clinic_location,
    PRIMARY KEY (professional_id, location_id)
);
CREATE TABLE IF NOT EXISTS availability (
    availability_id TEXT NOT NULL PRIMARY KEY,
    professional_id TEXT NOT NULL REFERENCES healthcare_professional,
    location_id     TEXT NOT NULL REFERENCES clinic_location,
    date            TEXT NOT NULL,
    start_time      TEXT NOT NULL,
    end_time        TEXT NOT NULL,
    status          TEXT NOT NULL,
    CHECK (start_time < end_time)
);
CREATE TABLE IF NOT EXISTS resource (
    resource_id TEXT NOT NULL PRIMARY KEY,
    name        TEXT NOT NULL,
    type        TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS medical_service (
    service_id        TEXT NOT NULL PRIMARY KEY,
    name              TEXT NOT NULL,
    requires_referral INTEGER NOT NULL,
    covered_by_ramq   INTEGER NOT NULL,
    specialty_name    TEXT NOT NULL REFERENCES specialty
);
CREATE TABLE IF NOT EXISTS service_resource (
    service_id  TEXT NOT NULL REFERENCES medical_service,
    resource_id TEXT NOT NULL REFERENCES resource,
    PRIMARY KEY (service_id, resource_id)
);
CREATE TABLE IF NOT EXISTS patient (
    patient_id       TEXT NOT NULL PRIMARY KEY,
    first_name       TEXT NOT NULL,
    last_name        TEXT NOT NULL,
    date_of_birth    TEXT NOT NULL,
    phone_number     TEXT NOT NULL,
    insurance_number TEXT UNIQUE,
    insurance_type   TEXT
);
CREATE TABLE IF NOT EXISTS referral (
    referral_id               TEXT NOT NULL PRIMARY KEY,
    patient_id                TEXT NOT NULL REFERENCES patient,
    referring_professional_id TEXT NOT NULL REFERENCES healthcare_professional,
    requested_specialty       TEXT REFERENCES specialty,
    requested_professional_id TEXT REFERENCES healthcare_professional,
    referral_type             TEXT NOT NULL,
    clinical_reason           TEXT NOT NULL,
    priority                  TEXT NOT NULL,
    status                    TEXT NOT NULL,
    CHECK (requested_specialty IS NOT NULL OR requested_professional_id IS NOT NULL)
);
CREATE TABLE IF NOT EXISTS appointment (
    appointment_id   TEXT NOT NULL PRIMARY KEY,
    patient_id       TEXT NOT NULL REFERENCES patient,
    professional_id  TEXT NOT NULL REFERENCES healthcare_professional,
    service_id       TEXT NOT NULL REFERENCES medical_service,
    location_id      TEXT NOT NULL REFERENCES clinic_location,
    availability_id  TEXT NOT NULL REFERENCES availability,
    referral_id      TEXT REFERENCES referral,
    date             TEXT NOT NULL,
    start_time       TEXT NOT NULL,
    end_time         TEXT NOT NULL,
    status           TEXT NOT NULL,
    arrival_time     TEXT,
    additional_notes TEXT,
    CHECK (start_time < end_time)
);
-- availability_id is {unique} among the appointments that occupy their slot. A cancelled appointment keeps the
-- reference (the column is not nullable) but its slot is free again (CO11).
CREATE UNIQUE INDEX IF NOT EXISTS appointment_occupied_slot ON appointment (availability_id) WHERE status <> 'CANCELLED';
CREATE TABLE IF NOT EXISTS appointment_resource (
    appointment_id TEXT NOT NULL REFERENCES appointment,
    resource_id    TEXT NOT NULL REFERENCES resource,
    PRIMARY KEY (appointment_id, resource_id)
);
CREATE TABLE IF NOT EXISTS waitlist_entry (
    entry_id        TEXT NOT NULL PRIMARY KEY,
    patient_id      TEXT NOT NULL REFERENCES patient,
    professional_id TEXT REFERENCES healthcare_professional,
    specialty_name  TEXT REFERENCES specialty,
    date_from       TEXT,
    date_to         TEXT,
    requested_at    TEXT NOT NULL,
    priority        INTEGER NOT NULL,
    status          TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS waitlist_declined_slot (
    entry_id        TEXT NOT NULL REFERENCES waitlist_entry,
    availability_id TEXT NOT NULL REFERENCES availability,
    PRIMARY KEY (entry_id, availability_id)
);
CREATE TABLE IF NOT EXISTS activity (
    activity_id INTEGER NOT NULL PRIMARY KEY,
    date        TEXT NOT NULL,
    time        TEXT NOT NULL,
    user_id     TEXT NOT NULL,
    action      TEXT NOT NULL,
    subject_id  TEXT,
    related_id  TEXT,
    description TEXT NOT NULL
);

-- Not in the data model, which has no table for these classes of the domain model: AdministrativeStaff,
-- Role and Consultation.
CREATE TABLE IF NOT EXISTS administrative_staff (
    staff_id TEXT NOT NULL PRIMARY KEY,
    name     TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS user_role (
    user_id TEXT NOT NULL PRIMARY KEY, -- a staff_id or a professional_id
    role    TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS consultation (
    consultation_id           TEXT NOT NULL PRIMARY KEY,
    appointment_id            TEXT NOT NULL UNIQUE REFERENCES appointment,
    observations              TEXT NOT NULL,
    diagnoses                 TEXT NOT NULL,
    treatment_recommendations TEXT NOT NULL,
    follow_up_requirements    TEXT NOT NULL,
    follow_up_id              TEXT REFERENCES appointment,
    ended                     INTEGER NOT NULL
);

-- Also not in the data model: the domain model's prescription and billing classes, and its associations
-- "Manages" (AdministrativeStaff) and "Is-offered" (WaitlistEntry - Appointment).
CREATE TABLE IF NOT EXISTS medication (
    medication_id TEXT NOT NULL PRIMARY KEY,
    name          TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS prescription (
    prescription_id TEXT NOT NULL PRIMARY KEY,
    consultation_id TEXT NOT NULL REFERENCES consultation,
    date            TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS prescribed_medication (
    prescription_id TEXT NOT NULL REFERENCES prescription,
    medication_id   TEXT NOT NULL REFERENCES medication,
    dosage          TEXT NOT NULL,
    frequency       TEXT NOT NULL,
    duration        TEXT NOT NULL,
    PRIMARY KEY (prescription_id, medication_id)
);
CREATE TABLE IF NOT EXISTS invoice (
    invoice_number TEXT NOT NULL PRIMARY KEY,
    appointment_id TEXT NOT NULL UNIQUE REFERENCES appointment,
    date           TEXT NOT NULL,
    total          TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS fee (
    invoice_number TEXT NOT NULL REFERENCES invoice,
    description    TEXT NOT NULL,
    amount         TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS payment (
    invoice_number TEXT NOT NULL REFERENCES invoice,
    date           TEXT NOT NULL,
    amount         TEXT NOT NULL,
    payment_method TEXT NOT NULL
);
CREATE TABLE IF NOT EXISTS appointment_manager (
    appointment_id TEXT NOT NULL PRIMARY KEY REFERENCES appointment,
    staff_id       TEXT NOT NULL REFERENCES administrative_staff
);
CREATE TABLE IF NOT EXISTS waitlist_manager (
    entry_id TEXT NOT NULL PRIMARY KEY REFERENCES waitlist_entry,
    staff_id TEXT NOT NULL REFERENCES administrative_staff
);
CREATE TABLE IF NOT EXISTS waitlist_offered (
    entry_id       TEXT NOT NULL PRIMARY KEY REFERENCES waitlist_entry,
    appointment_id TEXT NOT NULL REFERENCES appointment
);
