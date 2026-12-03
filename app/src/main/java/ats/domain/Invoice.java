package ats.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** UC15 and UC16. It gets its number and date when it is generated (CO24). */
public class Invoice {
    private final Appointment appointment;
    private final List<Fee> fees = new ArrayList<>();
    private final List<Payment> payments = new ArrayList<>();
    private String invoiceNumber;
    private LocalDate date;

    public Invoice(Appointment appointment) {
        this.appointment = appointment;
    }

    /** CO23 */
    public void recordFee(String description, BigDecimal amount) {
        if (description == null || description.isBlank()) {
            throw new BookingException("a fee needs a description");
        }
        fees.add(new Fee(description.trim(), money(amount)));
    }

    /** CO24. Also used when an invoice is read from the database. */
    public void generate(String number, LocalDate today) {
        requireFees();
        invoiceNumber = number;
        date = today;
        appointment.setInvoice(this);
    }

    public void requireFees() {
        if (fees.isEmpty()) {
            throw new BookingException("no fee recorded");
        }
    }

    /** CO26 */
    public Payment registerPayment(BigDecimal amount, String paymentMethod, LocalDate today) {
        BigDecimal paid = money(amount);
        if (paid.compareTo(getBalance()) > 0) {
            throw new BookingException("invalid amount");
        }
        if (paymentMethod == null || paymentMethod.isBlank()) {
            throw new BookingException("a payment method is required");
        }
        Payment payment = new Payment(today, paid, paymentMethod.trim());
        payments.add(payment);
        return payment;
    }

    /** A payment read from the database. */
    public void restore(Payment payment) {
        payments.add(payment);
    }

    /** Above zero, with no more than two decimals. */
    private static BigDecimal money(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.stripTrailingZeros().scale() > 2) {
            throw new BookingException("invalid amount");
        }
        return amount.setScale(2, RoundingMode.UNNECESSARY);
    }

    public BigDecimal getTotal() {
        return fees.stream().map(Fee::amount).reduce(BigDecimal.ZERO.setScale(2), BigDecimal::add);
    }

    public BigDecimal getBalance() {
        return payments.stream().map(Payment::amount).reduce(getTotal(), BigDecimal::subtract);
    }

    public InvoiceStatus getStatus() {
        if (getBalance().signum() == 0) {
            return InvoiceStatus.PAID;
        }
        return payments.isEmpty() ? InvoiceStatus.UNPAID : InvoiceStatus.PARTIALLY_PAID;
    }

    public Appointment getAppointment() { return appointment; }
    public String getInvoiceNumber() { return invoiceNumber; }
    public LocalDate getDate() { return date; }
    public List<Fee> getFees() { return Collections.unmodifiableList(fees); }
    public List<Payment> getPayments() { return Collections.unmodifiableList(payments); }

    @Override
    public String toString() {
        return String.format("%s of %s for appointment %s, %s: total %s, balance %s, %s", invoiceNumber, date,
                appointment.getAppointmentId(), appointment.getPatient().getFullName(), getTotal(), getBalance(), getStatus());
    }
}
