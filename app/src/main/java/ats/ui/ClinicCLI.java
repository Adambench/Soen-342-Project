package ats.ui;

import ats.domain.Invoice;
import ats.domain.Prescription;
import java.math.BigDecimal;
import ats.controller.AvailabilityController;
import ats.Clinic;
import ats.domain.Activity;
import ats.domain.Appointment;
import ats.domain.Availability;
import ats.domain.BookingException;
import ats.domain.ClinicLocation;
import ats.domain.Consultation;
import ats.domain.ExportFilter;
import ats.domain.HealthcareProfessional;
import ats.domain.MonthlyPattern;
import ats.domain.OfferResponse;
import ats.domain.Patient;
import ats.domain.Permission;
import ats.domain.RecurrencePattern;
import ats.domain.Referral;
import ats.domain.Resource;
import ats.domain.ReferralStatus;
import ats.domain.ResourceType;
import ats.domain.Role;
import ats.domain.SlotUnavailableException;
import ats.domain.Specialty;
import ats.domain.User;
import ats.domain.WaitlistEntry;
import ats.domain.WeeklyPattern;
import ats.domain.WorkingHours;

import java.time.temporal.ChronoUnit;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/** Command-line UI. It only reads input, calls a controller, and prints the result (Model-View Separation). */
public class ClinicCLI {
    /** One line of the menu. A user sees the commands their role allows; permission null means everyone. */
    private record Command(int number, String label, Permission permission, Runnable action) {
    }

    private final Clinic clinic;
    private final Clock clock;
    private final Console console = new Console();
    private final List<Command> commands = new ArrayList<>();

    public ClinicCLI(Clinic clinic, Clock clock) {
        this.clinic = clinic;
        this.clock = clock;
        add("Register patient", Permission.REGISTER_PATIENT, this::registerPatient);
        add("Search patient", Permission.SEARCH_PATIENT, this::searchPatient);
        add("Search availability", Permission.SEARCH_AVAILABILITY, this::searchAvailability);
        add("Make availability", Permission.MANAGE_AVAILABILITY, this::makeAvailability);
        add("Import availabilities from CSV", Permission.MANAGE_AVAILABILITY, this::importAvailabilities);
        add("Export availabilities to CSV", Permission.MANAGE_AVAILABILITY, this::exportAvailabilities);
        add("Book appointment", Permission.BOOK_APPOINTMENT, this::bookAppointment);
        add("List appointments", Permission.VIEW_APPOINTMENTS, this::listAppointments);
        add("Confirm appointment", Permission.MANAGE_APPOINTMENTS, this::confirmAppointment);
        add("Reschedule appointment", Permission.BOOK_APPOINTMENT, this::rescheduleAppointment);
        add("Cancel appointment", Permission.BOOK_APPOINTMENT, this::cancelAppointment);
        add("Register patient arrival", Permission.MANAGE_APPOINTMENTS, this::registerArrival);
        add("Export appointments to iCalendar (.ics)", Permission.EXPORT_CALENDAR, this::promptExport);
        add("Add patient to waiting list", Permission.MANAGE_WAITLIST, this::addToWaitingList);
        add("View waiting list", Permission.MANAGE_WAITLIST, this::viewWaitingList);
        add("Change waiting list priority", Permission.MANAGE_WAITLIST, this::changeWaitlistPriority);
        add("Remove from waiting list", Permission.MANAGE_WAITLIST, this::removeFromWaitingList);
        add("Offer a free slot to the waiting list", Permission.MANAGE_WAITLIST, this::offerSlot);
        add("Conduct consultation", Permission.CLINICAL_ACCESS, this::conductConsultation);
        add("View clinical record", Permission.CLINICAL_ACCESS, this::viewClinicalRecord);
        add("Issue referral", Permission.ISSUE_REFERRAL, this::issueReferral);
        add("Update referral status", Permission.UPDATE_REFERRAL, this::updateReferralStatus);
        add("Add professional", Permission.ADMINISTER_SYSTEM, this::addProfessional);
        add("Update professional", Permission.ADMINISTER_SYSTEM, this::updateProfessional);
        add("Add staff member", Permission.ADMINISTER_SYSTEM, this::addStaff);
        add("Assign role", Permission.ADMINISTER_SYSTEM, this::assignRole);
        add("View activity log", Permission.ADMINISTER_SYSTEM, this::viewActivityLog);
        add("Add medical service", Permission.ADMINISTER_SYSTEM, this::addMedicalService);
        add("Add resource", Permission.ADMINISTER_SYSTEM, this::addResource);
        add("Remove resource", Permission.ADMINISTER_SYSTEM, this::removeResource);
        add("Set the resources a service requires", Permission.ADMINISTER_SYSTEM, this::setRequiredResources);
        add("List professionals, services, locations, resources", null, this::listReferenceData);
        add("Close appointment", Permission.CLOSE_APPOINTMENT, this::closeAppointment);
        add("Add external physician", Permission.ADMINISTER_SYSTEM, this::addExternalPhysician);
        add("Generate invoice", Permission.BILLING, this::generateInvoice);
        add("Register payment", Permission.BILLING, this::registerPayment);
    }

    private void add(String label, Permission permission, Runnable action) {
        commands.add(new Command(commands.size() + 1, label, permission, action));
    }

    // ---------------------------------------------------------------- session and menu

    public void run() {
        System.out.println("=== Appointment Tracking System ===   today: " + today());
        try {
            while (login()) {
                runMenu();
            }
        } catch (Console.InputEnded e) {
            System.out.println();
        }
        System.out.println("Bye.");
    }

    /** False when the user wants to leave. */
    private boolean login() {
        System.out.println();
        System.out.println("Log in (blank to exit):");
        clinic.users.getAll().forEach(u -> System.out.println("  " + u.getUserId() + "  " + u.getFullName() + ", " + u.getRole()));
        System.out.println("  A patient logs in with their patient id.");
        while (true) {
            String userId = console.optional("User id");
            if (userId == null) {
                return false;
            }
            try {
                clinic.session.login(userId);
                return true;
            } catch (BookingException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
    }

    private void runMenu() {
        while (true) {
            User user = clinic.session.getUser();
            System.out.println();
            System.out.println("--- " + user.getFullName() + " (" + user.getRole() + ") ---");
            for (Command c : commands) {
                if (c.permission() == null || user.can(c.permission())) {
                    System.out.printf("%3d  %s%n", c.number(), c.label());
                }
            }
            System.out.println("  0  Log out");
            Integer choice = console.optionalNumber("Choice", 0, commands.size());
            if (choice == null) {
                continue;
            }
            if (choice == 0) {
                clinic.session.logout();
                return;
            }
            execute(commands.get(choice - 1));
        }
    }

    /** The number of a hidden command is refused, and the attempt is logged. */
    private void execute(Command c) {
        System.out.println("[" + c.label() + "]");
        try {
            if (c.permission() != null) {
                clinic.session.require(c.permission());
            }
            c.action().run();
        } catch (BookingException e) {
            System.out.println("Error: " + e.getMessage());
        }
    }

    // ---------------------------------------------------------------- patients

    private void registerPatient() {
        String first = console.required("First name");
        String last = console.required("Last name");
        LocalDate dob = console.date("Date of birth");
        String phone = console.required("Phone");
        String ramq = console.optional("RAMQ number (blank if none)");
        System.out.println("Registered: " + clinic.patientController.registerPatient(first, last, dob, phone, ramq));
    }

    private void searchPatient() {
        List<Patient> found = clinic.patientController.searchPatient(
                console.required("RAMQ number, birth date, phone or name"));
        if (found.isEmpty()) {
            System.out.println("No patient found.");
        }
        for (Patient p : found) {
            System.out.println("  " + p);
            p.getReferrals().forEach(r -> System.out.println("       referral " + r));
        }
    }

    /** A patient is always themself; other users who may not search for patients must know the id. */
    private String askPatientId() {
        if (isPatient()) {
            return clinic.session.getUser().getUserId();
        }
        if (!clinic.session.getUser().can(Permission.SEARCH_PATIENT)) {
            return console.required("Patient id");
        }
        String id = console.optional("Patient id (blank = list the patients)");
        if (id == null) {
            print(clinic.patientController.listPatients(), "No patient registered yet.");
            id = console.required("Patient id");
        }
        return id;
    }

    // ---------------------------------------------------------------- availabilities

    private void searchAvailability() {
        System.out.println("Leave a criterion blank to ignore it.");
        String hp = console.optional("Professional id");
        String specialty = console.optional("Specialty");
        LocalDate dateFrom = console.optionalDate("From date");
        LocalDate dateTo = console.optionalDate("To date");
        LocalTime timeFrom = console.optionalTime("From time");
        LocalTime timeTo = console.optionalTime("To time");
        try {
            print(clinic.availabilityController.searchAvailability(hp, specialty, dateFrom, dateTo, timeFrom, timeTo),
                    "No availability. The patient can be added to the waiting list.");
        } catch (BookingException e) {
            if (!e.getMessage().equals(AvailabilityController.NO_MATCHING_PROFESSIONAL)) {
                throw e;
            }
            System.out.println(e.getMessage());
        }
    }

    private void makeAvailability() {
        print(clinic.professionals.getAll(), "No professional yet.");
        String hp = console.required("Professional id");
        String loc = askLocationId();
        LocalDate start = console.date("Start date");
        LocalDate end = console.date("End date");
        RecurrencePattern pattern = console.orDefault("Repeat: W = days of the week, M = monthly", "W").toUpperCase().startsWith("M")
                ? new MonthlyPattern(console.number("Day of month (1-31)", 1, 31))
                : new WeeklyPattern(console.daysOfWeek("Days of the week, e.g. MON,WED"));
        LocalTime from = console.time("Start time");
        LocalTime to = console.time("End time");
        Integer minutes = console.optionalNumber("Slot length in minutes (blank = 30)", 5, 480);
        List<Availability> created = clinic.availabilityController.makeAvailability(hp, loc, start, end, pattern, from, to,
                minutes == null ? 30 : minutes);
        List<String> skipped = clinic.availabilityController.getLastSkipped();
        System.out.println(created.size() + " availabilities created (" + pattern + ")"
                + (skipped.isEmpty() ? "" : ", " + skipped.size() + " skipped because they overlap existing slots") + ".");
        skipped.forEach(s -> System.out.println("  skipped " + s));
        if (!created.isEmpty()) {
            System.out.println("  first: " + created.get(0));
            System.out.println("  last:  " + created.get(created.size() - 1));
        }
    }

    private void importAvailabilities() {
        int n = clinic.availabilityController.importAvailabilities(
                console.orDefault("CSV file to import", "data/availabilities.csv"));
        System.out.println(n + " availabilities imported.");
        List<String> professionals = clinic.availabilityController.getLastImportedProfessionals();
        List<String> specialties = clinic.availabilityController.getLastImportedSpecialties();
        System.out.println("  professionals created: " + (professionals.isEmpty() ? "none" : join(professionals)));
        System.out.println("  specialties created: " + (specialties.isEmpty() ? "none" : join(specialties)));
        clinic.availabilityController.getLastImportErrors().forEach(e -> System.out.println("  rejected " + e));
    }

    private void exportAvailabilities() {
        String path = console.orDefault("CSV file to write", "export/availabilities.csv");
        System.out.println(clinic.availabilityController.exportAvailabilities(path) + " availabilities exported to " + path);
    }

    // ---------------------------------------------------------------- appointments

    private void bookAppointment() {
        String patientId = askPatientId();
        String serviceId = askServiceId();
        for (HealthcareProfessional hp : clinic.professionals.getAll()) {
            if (hp.offers(clinic.services.findById(serviceId))) {
                System.out.println("  " + hp);
            }
        }
        String professionalId = console.required("Professional id");
        String locationId = askLocationId();
        showOpenSlots(professionalId); // UC3 includes Search availability
        LocalDate date = console.date("Date");
        LocalTime time = console.time("Time");
        if (book(patientId, serviceId, professionalId, locationId, date, time) == null
                && console.yes("Place the patient on the waiting list?")) {
            System.out.println("Added: " + clinic.waitlistController.requestWaitlistPlacement(patientId, professionalId,
                    null, console.optionalDate("From date"), console.optionalDate("To date")));
        }
    }

    private void showOpenSlots(String professionalId) {
        List<Availability> open = clinic.availabilityController.openSlotsForBooking(professionalId, today());
        if (open.isEmpty()) {
            System.out.println("This professional has no open slot from today.");
            return;
        }
        System.out.println("First open slots:");
        print(open.subList(0, Math.min(5, open.size())), "");
    }

    /** UC3 with UC4 and UC5. Returns null when the user gives up. */
    private Appointment book(String patientId, String serviceId, String professionalId, String locationId,
                             LocalDate date, LocalTime time) {
        if (!clinic.bookingController.checkAvailability(patientId, professionalId, serviceId, locationId, date, time)) {
            Availability chosen = chooseSlot(clinic.bookingController.getProposedSlots());
            if (chosen == null) {
                return null;
            }
            date = chosen.getDate();
            time = chosen.getStartTime();
            clinic.bookingController.selectSlot(date, time);
        }
        System.out.println("Slot held: " + clinic.bookingController.getHeldSlot());
        if (date.isBefore(today())) {
            System.out.println("Note: this date is in the past.");
        }
        List<Referral> referrals = clinic.bookingController.verifyReferralRequirement(patientId, serviceId, professionalId);
        if (referrals.isEmpty()) {
            System.out.println("no referral required, booking may proceed");
        } else {
            referrals.forEach(r -> System.out.println("  " + r + ", clinical reason: " + r.getClinicalReason()));
            clinic.bookingController.selectReferral(console.orDefault("Referral id", referrals.get(0).getReferralId()));
            System.out.println("referral linked to the appointment request");
        }
        Set<Resource> required = clinic.services.findById(serviceId).getRequiredResources();
        if (!required.isEmpty()) { // Allocate required resources, included in UC3
            System.out.println("The service requires: " + join(required.stream().map(Resource::toString).toList()));
        }
        Appointment a = clinic.bookingController.bookAppointment(patientId, professionalId, serviceId, locationId, date, time);
        if (!required.isEmpty()) {
            System.out.println("Resources reserved for " + a.getDate() + " " + a.getStartTime() + "-" + a.getEndTime() + ": "
                    + join(a.getReservedResources().stream().map(Resource::getName).toList()));
        }
        System.out.println("Booked: " + a);
        return a;
    }

    /** The numbered list of alternatives. Null when there is none or the user picks none. */
    private Availability chooseSlot(List<Availability> proposed) {
        if (proposed.isEmpty()) {
            System.out.println("Slot unavailable, and this professional has no later free slot. "
                    + "The patient can be added to the waiting list.");
            return null;
        }
        System.out.println("Slot unavailable. Next available slots:");
        for (int i = 0; i < proposed.size(); i++) {
            System.out.println("  " + (i + 1) + ". " + proposed.get(i));
        }
        Integer pick = console.optionalNumber("Pick a number (blank to give up)", 1, proposed.size());
        if (pick == null) {
            System.out.println("Nothing changed.");
            return null;
        }
        return proposed.get(pick - 1);
    }

    private void listAppointments() {
        System.out.println("Leave a criterion blank to ignore it.");
        String patientId = console.optional("Patient id");
        String hp = console.optional("Professional id");
        LocalDate from = console.optionalDate("From date");
        LocalDate to = console.optionalDate("To date");
        print(clinic.appointmentController.listAppointments(patientId, hp, from, to), "No appointment.");
    }

    private void confirmAppointment() {
        System.out.println("Confirmed: " + clinic.appointmentController.confirmAppointment(console.required("Appointment id")));
    }

    private void rescheduleAppointment() {
        String id = askOwnOrAnyAppointmentId();
        LocalDate date = console.date("New date");
        LocalTime time = console.time("New time");
        Availability freed;
        try {
            freed = clinic.appointmentController.rescheduleAppointment(id, date, time);
        } catch (SlotUnavailableException e) {
            Availability chosen = chooseSlot(e.getProposedSlots());
            if (chosen == null) {
                return;
            }
            freed = clinic.appointmentController.rescheduleAppointment(id, chosen.getDate(), chosen.getStartTime());
        }
        System.out.println("Rescheduled: " + clinic.patients.findAppointment(id));
        offerToWaitingList(freed);
    }

    private void cancelAppointment() {
        String id = askOwnOrAnyAppointmentId();
        Availability freed = clinic.appointmentController.cancelAppointment(id);
        System.out.println("Cancelled: " + clinic.patients.findAppointment(id));
        offerToWaitingList(freed);
    }

    /** A patient is shown their appointments first, as they have no "List appointments". */
    private String askOwnOrAnyAppointmentId() {
        if (isPatient()) {
            print(clinic.appointmentController.ownUpcomingAppointments(), "You have no upcoming appointment.");
        }
        return console.required("Appointment id");
    }

    private boolean isPatient() {
        return clinic.session.getUser().getRole() == Role.PATIENT;
    }

    private void registerArrival() {
        print(clinic.appointmentController.findAppointment(askPatientId(), today()), "");
        LocalTime time = console.optionalTime("Arrival time, blank = now");
        System.out.println("Arrived: " + clinic.appointmentController.registerArrival(
                time != null ? time : LocalTime.now(clock).truncatedTo(ChronoUnit.MINUTES)));
    }

    private void promptExport() {
        System.out.println("  1. A professional   2. A patient   3. A type of referral");
        int kind = console.number("Export appointments of", 1, 3);
        String subject = kind == 1 ? console.required("Professional id") : kind == 2 ? askPatientId()
                : console.optional("Specialty the referral requests (blank = all referrals)");
        LocalDate start = console.optionalDate("Start date, blank = today");
        String path = console.orDefault("File to write", "export/"
                + (subject == null ? "referrals" : subject.toLowerCase().replace(' ', '_')) + ".ics");
        int n = clinic.exportController.exportAppointments(ExportFilter.values()[kind - 1], subject, start, path);
        System.out.println(n == 0 ? "No appointments to export" : n + " appointments exported to " + path);
    }

    private void closeAppointment() {
        String id = console.required("Appointment id");
        System.out.println("Finalized: " + clinic.appointmentController.closeAppointment(id,
                console.optional("Additional notes")));
    }

    // ---------------------------------------------------------------- billing

    private void generateInvoice() {
        Appointment a = clinic.billingController.startInvoice(console.required("Appointment id"));
        System.out.println("Appointment: " + a);
        System.out.println("Patient: " + a.getPatient());
        System.out.println("Service: " + a.getService());
        String description;
        while ((description = console.optional("Fee description (blank = done)")) != null) {
            try {
                System.out.println("fee recorded, running total "
                        + clinic.billingController.recordFee(description, askAmount()));
            } catch (BookingException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
        Invoice i = clinic.billingController.generateInvoice();
        System.out.println("Invoice " + i.getInvoiceNumber() + " generated, total " + i.getTotal());
    }

    private void registerPayment() {
        Invoice i = clinic.billingController.selectInvoice(console.required("Invoice number"));
        System.out.println(i);
        i.getFees().forEach(f -> System.out.println("  fee " + f.description() + " " + f.amount()));
        System.out.println("Outstanding balance: " + i.getBalance());
        i = clinic.billingController.registerPayment(askAmount(), console.required("Payment method"));
        System.out.println("Payment confirmed, invoice " + i.getInvoiceNumber() + " is " + i.getStatus()
                + ", balance " + i.getBalance());
    }

    private BigDecimal askAmount() {
        try {
            return new BigDecimal(console.required("Amount"));
        } catch (NumberFormatException e) {
            throw new BookingException("invalid amount");
        }
    }

    // ---------------------------------------------------------------- waiting list

    private void addToWaitingList() {
        String patientId = askPatientId();
        System.out.println("Give at least one of: professional, specialty, date range.");
        String hp = console.optional("Professional id");
        String specialty = console.optional("Specialty");
        LocalDate from = console.optionalDate("From date");
        LocalDate to = console.optionalDate("To date");
        System.out.println("Added: " + clinic.waitlistController.addToWaitingList(patientId, hp, specialty, from, to));
    }

    private void viewWaitingList() {
        String hp = console.optional("Professional id (blank = any)");
        String specialty = console.optional("Specialty (blank = any)");
        print(clinic.waitlistController.viewWaitingList(hp, specialty), "No patient is waiting.");
    }

    private void changeWaitlistPriority() {
        List<WaitlistEntry> waiting = clinic.waitlistController.viewWaitingList(null, null);
        print(waiting, "No patient is waiting.");
        if (!waiting.isEmpty()) {
            String entryId = console.required("Waitlist entry id");
            clinic.waitlistController.changeWaitlistPriority(entryId, console.number("New priority, 1 = first", 1, waiting.size()));
            System.out.println("entry updated, list reordered");
            print(clinic.waitlistController.viewWaitingList(null, null), "");
        }
    }

    private void removeFromWaitingList() {
        print(clinic.waitlistController.viewWaitingList(null, null), "No patient is waiting.");
        clinic.waitlistController.removeFromWaitingList(console.required("Waitlist entry id"));
        System.out.println("entry removed");
    }

    private void offerSlot() {
        String id = console.required("Availability id of the free slot, e.g. AV3");
        Availability slot = clinic.professionals.findAvailability(id);
        if (slot == null) {
            throw new BookingException("unknown availability " + id);
        }
        offerToWaitingList(slot);
    }

    /** Offers a slot by phone to the eligible patients, by priority, until one accepts. */
    private void offerToWaitingList(Availability slot) {
        if (slot == null || !slot.isFree() || slot.getDate().isBefore(today())
                || !clinic.session.getUser().can(Permission.MANAGE_WAITLIST)) {
            return;
        }
        String slotId = slot.getAvailabilityId();
        System.out.println("Free slot: " + slot);
        while (console.yes("Offer the slot to the next patient on the waiting list?")) {
            WaitlistEntry entry = clinic.waitlistController.offerAppointment(slotId); // "no eligible patient" ends it
            System.out.println(entry.getEntryId() + ": call " + entry.getPatient().getFullName() + ", tel "
                    + entry.getPatient().getPhoneNumber() + ", about " + slot);
            if (console.yes("Did the patient accept?")) {
                clinic.waitlistController.recordOfferResponse(entry.getEntryId(), slotId, OfferResponse.ACCEPTED);
                System.out.println("accepted (" + entry.getPatient().getPatientId() + ", " + slotId + ")");
                bookForWaitlistedPatient(entry, slot);
                return;
            }
            clinic.waitlistController.recordOfferResponse(entry.getEntryId(), slotId, OfferResponse.DECLINED);
            if (console.yes("Remove the patient from the waiting list?")) {
                clinic.waitlistController.removeFromWaitingList(entry.getEntryId());
                System.out.println("entry removed");
            }
        }
    }

    private void bookForWaitlistedPatient(WaitlistEntry entry, Availability slot) {
        Appointment booked = null;
        try {
            booked = book(entry.getPatient().getPatientId(), askServiceId(), slot.getProfessional().getProfessionalId(),
                    slot.getLocation().getLocationId(), slot.getDate(), slot.getStartTime());
        } finally {
            if (booked != null) {
                clinic.waitlistController.completeOffer(entry.getEntryId(), booked.getAppointmentId());
            } else {
                clinic.waitlistController.returnToWaiting(entry.getEntryId());
                System.out.println("Not booked: the patient keeps their place on the waiting list.");
            }
        }
    }

    // ---------------------------------------------------------------- clinical

    private void conductConsultation() {
        LocalDate today = today();
        print(clinic.consultationController.ownAppointments(today), "You have no appointment today.");
        Consultation c = clinic.consultationController.startConsultation(console.required("Appointment id"));
        Patient p = c.getAppointment().getPatient();
        System.out.println("Consultation " + c.getConsultationId() + " with " + p);
        printClinicalRecord(clinic.consultationController.viewClinicalRecord(p.getPatientId()));
        clinic.consultationController.recordClinicalInfo(
                askText("Observations", c.getObservations()),
                askText("Diagnoses", c.getDiagnoses()),
                askText("Treatment recommendations", c.getTreatmentRecommendations()),
                askText("Follow-up requirements", c.getFollowUpRequirements()));
        System.out.println("Clinical information saved.");
        if (console.yes("Issue a prescription?")) { // UC11 extends UC10
            try {
                issuePrescription(c.getConsultationId());
            } catch (BookingException e) { // the consultation goes on
                System.out.println("Prescription not issued: " + e.getMessage());
            }
        }
        if (c.getFollowUp() == null && console.yes("Book a follow-up appointment?")) {
            try {
                requestFollowUp();
            } catch (BookingException e) { // the consultation goes on
                System.out.println("Follow-up not booked: " + e.getMessage());
            }
        }
        if (console.yes("Close and finalize the appointment?")) {
            Appointment a = clinic.consultationController.endConsultation(
                    console.optional("Additional notes"));
            System.out.println("Finalized: " + a);
        } else {
            System.out.println("Left open. Choose this command again to continue it.");
        }
    }

    /** startPrescription -> addMedication* -> finalizePrescription. */
    private void issuePrescription(String consultationId) {
        Consultation c = clinic.prescriptionController.startPrescription(consultationId);
        System.out.println("Prescription for " + c.getAppointment().getPatient());
        System.out.println("  consultation " + c);
        print(clinic.medications.getAll(), "No medication.");
        String medicationId;
        while ((medicationId = console.optional("Medication id (blank = done)")) != null) {
            try {
                clinic.prescriptionController.addMedication(medicationId, console.optional("Dosage"),
                        console.optional("Frequency"), console.optional("Duration"));
                System.out.println("medication added");
            } catch (BookingException e) {
                System.out.println("Error: " + e.getMessage());
            }
        }
        Prescription p = clinic.prescriptionController.finalizePrescription();
        System.out.println("Prescription issued: " + p);
    }

    private void requestFollowUp() {
        LocalDate date = console.date("Follow-up date");
        LocalTime time = console.time("Follow-up time");
        Appointment followUp;
        try {
            followUp = clinic.consultationController.requestFollowUp(date, time);
        } catch (SlotUnavailableException e) {
            Availability chosen = chooseSlot(e.getProposedSlots());
            if (chosen == null) {
                return;
            }
            followUp = clinic.consultationController.requestFollowUp(chosen.getDate(), chosen.getStartTime());
        }
        System.out.println("Booked: " + followUp);
    }

    private void viewClinicalRecord() {
        printClinicalRecord(clinic.consultationController.viewClinicalRecord(askPatientId()));
    }

    private void printClinicalRecord(Patient p) {
        System.out.println("Clinical record " + p.getClinicalRecord().getRecordId() + " of " + p.getFullName() + ":");
        print(p.getClinicalRecord().getConsultations(), "  no consultation yet");
        p.getReferrals().forEach(r -> System.out.println("  referral " + r + ", reason: " + r.getClinicalReason()));
    }

    private void issueReferral() {
        Patient p = clinic.referralController.startReferral(askPatientId());
        System.out.println("Referral for " + p);
        System.out.println("Give the requested specialty, the requested professional, or both.");
        System.out.println("  Specialties: " + join(clinic.specialties.getAll().stream().map(Specialty::getName).toList()));
        String specialty = console.optional("Requested specialty");
        String requested = console.optional("Requested professional id");
        String reason = console.optional("Clinical reason");
        String priority = console.orDefault("Priority", "Routine");
        Referral r = clinic.referralController.enterReferralDetails(specialty, requested, reason, priority);
        System.out.println("Issued: " + r + ", clinical reason: " + r.getClinicalReason());
    }

    private void updateReferralStatus() {
        String id = console.required("Referral id");
        System.out.println("Updated: " + clinic.referralController.updateReferralStatus(id,
                console.choice("New status", ReferralStatus.class)));
    }

    // ---------------------------------------------------------------- administration

    private void addProfessional() {
        String first = console.required("First name");
        String last = console.required("Last name");
        String title = console.orDefault("Title", "Dr.");
        String info = console.optional("Professional information (licence number, languages...)");
        List<String> specialties = askSpecialties("");
        List<String> locations = askLocations("");
        System.out.println("Added: " + clinic.administrationController.addProfessional(first, last, title, info,
                specialties, locations, askWorkingHours("Set the working hours now?")));
    }

    /** Null when the user does not want to set them. */
    private WorkingHours askWorkingHours(String question) {
        if (!console.yes(question)) {
            return null;
        }
        String location = askLocationId();
        LocalDate from = console.date("From date");
        LocalDate to = console.date("To date");
        Set<DayOfWeek> days = console.daysOfWeek("Days of the week, e.g. MON,WED");
        LocalTime start = console.time("Start time");
        LocalTime end = console.time("End time");
        Integer minutes = console.optionalNumber("Slot length in minutes (blank = 30)", 5, 480);
        return new WorkingHours(location, from, to, days, start, end, minutes == null ? 30 : minutes);
    }

    private void addExternalPhysician() {
        System.out.println("Added: " + clinic.administrationController.addExternalPhysician(console.required("Name")));
    }

    private void updateProfessional() {
        print(clinic.professionals.getAll(), "No professional yet.");
        String id = console.required("Professional id");
        HealthcareProfessional hp = clinic.professionals.findById(id);
        if (hp == null) {
            throw new BookingException("unknown professional " + id);
        }
        System.out.println("Press Enter to keep a value.");
        String first = console.orDefault("First name", hp.getFirstName());
        String last = console.orDefault("Last name", hp.getLastName());
        String title = console.orDefault("Title", hp.getTitle());
        String info = askText("Professional information", hp.getProfessionalInfo());
        List<String> specialties = askSpecialties(hp.getSpecialtyNames());
        List<String> locations = askLocations(join(hp.getLocations().stream().map(ClinicLocation::getLocationId).toList()));
        System.out.println("Updated: " + clinic.administrationController.updateProfessional(id, first, last, title, info,
                specialties, locations, askWorkingHours("Change the working hours?")));
    }

    private List<String> askSpecialties(String current) {
        System.out.println("  Specialties: " + join(clinic.specialties.getAll().stream().map(Specialty::getName).toList()));
        return console.list("Specialties, separated by commas", current);
    }

    private List<String> askLocations(String current) {
        print(clinic.locations.getAll(), "");
        return console.list("Location ids, separated by commas", current);
    }

    private void addStaff() {
        String name = console.required("Name");
        System.out.println("Added: " + clinic.administrationController.addStaff(name, console.choice("Role", Role.class)));
    }

    private void assignRole() {
        for (User u : clinic.administrationController.listUsers()) {
            System.out.println("  " + u.getUserId() + "  " + u.getFullName() + ", " + u.getRole());
        }
        String id = console.required("User id");
        User u = clinic.administrationController.assignRole(id, console.choice("Role", Role.class));
        System.out.println(u.getFullName() + " is now " + u.getRole());
    }

    private void viewActivityLog() {
        LocalDate from = console.optionalDate("From date, blank = first");
        LocalDate to = console.optionalDate("To date, blank = last");
        List<Activity> found = clinic.administrationController.viewActivityLog(from, to);
        print(found, "No activity.");
    }

    private void addMedicalService() {
        String name = console.required("Service name");
        String specialty = console.required("Specialty");
        boolean referral = console.yes("Referral required?");
        boolean ramq = console.yes("Covered by RAMQ?");
        System.out.println("Added: " + clinic.administrationController.addMedicalService(name, specialty, referral, ramq));
    }

    private void addResource() {
        String name = console.required("Resource name");
        System.out.println("Added: " + clinic.administrationController.addResource(name, console.choice("Type", ResourceType.class)));
    }

    private void removeResource() {
        print(clinic.resources.getAll(), "No resource.");
        clinic.administrationController.removeResource(console.required("Resource id"));
        System.out.println("Removed.");
    }

    private void setRequiredResources() {
        print(clinic.services.getAll(), "");
        String serviceId = console.required("Service id"); // the controller reports an unknown one
        print(clinic.resources.getAll(), "No resource.");
        List<String> ids = console.list("Resource ids, separated by commas (blank = none)", "");
        System.out.println("Updated: " + clinic.administrationController.setRequiredResources(serviceId, ids));
    }

    // ---------------------------------------------------------------- shared

    private void listReferenceData() {
        System.out.println("Professionals:");
        print(clinic.professionals.getAll(), "  none");
        System.out.println("Medical services:");
        print(clinic.services.getAll(), "  none");
        System.out.println("Locations:");
        print(clinic.locations.getAll(), "  none");
        System.out.println("Resources:");
        print(clinic.resources.getAll(), "  none");
    }

    private String askServiceId() {
        print(clinic.services.getAll(), "");
        String id = console.required("Service id");
        if (clinic.services.findById(id) == null) {
            throw new BookingException("unknown medical service " + id);
        }
        return id;
    }

    private String askLocationId() {
        print(clinic.locations.getAll(), "");
        return console.orDefault("Location id", clinic.locations.getDefault().getLocationId());
    }

    /** Enter keeps the current text. */
    private String askText(String prompt, String current) {
        return current.isEmpty() ? console.optional(prompt) : console.orDefault(prompt, current);
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static String join(Collection<String> names) {
        return names.stream().collect(Collectors.joining(", "));
    }

    private static void print(Collection<?> items, String whenEmpty) {
        if (items.isEmpty() && !whenEmpty.isEmpty()) {
            System.out.println(whenEmpty);
        }
        items.forEach(i -> System.out.println("  " + i));
    }
}
