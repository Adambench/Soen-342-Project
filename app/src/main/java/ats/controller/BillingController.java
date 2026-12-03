package ats.controller;

import ats.catalog.InvoiceRegistry;
import ats.catalog.PatientRegistry;
import ats.domain.Appointment;
import ats.domain.AppointmentStatus;
import ats.domain.BookingException;
import ats.domain.Invoice;
import ats.domain.Permission;
import ats.domain.UnitOfWork;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;

import static ats.controller.Lookup.require;

/** UC15 Generate invoice and UC16 Register payment. */
public class BillingController {
    private final PatientRegistry patients;
    private final InvoiceRegistry invoices;
    private final Session session;
    private final UnitOfWork uow;
    private final Clock clock;
    private Invoice draft;    // started, not yet generated
    private Invoice selected; // for payment

    public BillingController(PatientRegistry patients, InvoiceRegistry invoices, Session session, UnitOfWork uow,
                             Clock clock) {
        this.patients = patients;
        this.invoices = invoices;
        this.session = session;
        this.uow = uow;
        this.clock = clock;
    }

    /** CO22. Returns the appointment, with its patient and service. */
    public Appointment startInvoice(String appointmentId) {
        session.require(Permission.BILLING);
        draft = null;
        Appointment a = require(patients.findAppointment(appointmentId), "appointment not found");
        if (a.getService().isCoveredByRAMQ()) {
            throw new BookingException("covered by insurance");
        }
        if (a.getInvoice() != null) {
            throw new BookingException("invoice already exists (" + a.getInvoice().getInvoiceNumber() + ")");
        }
        if (a.getStatus() != AppointmentStatus.COMPLETED) {
            throw new BookingException("only a completed appointment can be invoiced (status " + a.getStatus() + ")");
        }
        draft = new Invoice(a);
        return a;
    }

    /** CO23. Returns the running total. */
    public BigDecimal recordFee(String description, BigDecimal amount) {
        Invoice i = draft();
        i.recordFee(description, amount);
        return i.getTotal();
    }

    /** CO24 */
    public Invoice generateInvoice() {
        Invoice i = draft();
        i.requireFees();
        if (i.getAppointment().getInvoice() != null) {
            throw new BookingException("invoice already exists");
        }
        i.generate(uow.nextId("INV"), LocalDate.now(clock));
        invoices.add(i);
        uow.registerNew(i);
        session.logAndCommit("GENERATE_INVOICE", i.getInvoiceNumber(), i.getAppointment().getAppointmentId());
        draft = null;
        return i;
    }

    /** CO25 */
    public Invoice selectInvoice(String invoiceNumber) {
        session.require(Permission.BILLING);
        selected = null;
        Invoice i = require(invoices.findByNumber(invoiceNumber), "invoice not found");
        if (i.getBalance().signum() == 0) {
            throw new BookingException("already paid");
        }
        selected = i;
        return i;
    }

    /** CO26. Returns the invoice, with its new status. */
    public Invoice registerPayment(BigDecimal amount, String paymentMethod) {
        session.require(Permission.BILLING);
        Invoice i = require(selected, "select an invoice first");
        i.registerPayment(amount, paymentMethod, LocalDate.now(clock));
        uow.registerDirty(i);
        session.logAndCommit("REGISTER_PAYMENT", i.getInvoiceNumber(), null);
        selected = null;
        return i;
    }

    private Invoice draft() {
        session.require(Permission.BILLING);
        return require(draft, "no invoice under way");
    }
}
