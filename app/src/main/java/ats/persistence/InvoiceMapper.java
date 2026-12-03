package ats.persistence;

import ats.domain.Appointment;
import ats.domain.Fee;
import ats.domain.Invoice;
import ats.domain.Payment;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Map;

/** Amounts are stored as text, so that they stay exact. */
class InvoiceMapper extends DataMapper<Invoice> {
    InvoiceMapper(Database db, IdentityMap loaded) {
        super(db, loaded, "invoice");
    }

    @Override
    Map<String, Object> toRow(Invoice i) {
        return row("invoice_number", i.getInvoiceNumber(), "appointment_id", i.getAppointment().getAppointmentId(),
                "date", i.getDate(), "total", i.getTotal().toPlainString());
    }

    @Override
    Invoice fromRow(ResultSet rs) throws SQLException {
        String number = rs.getString("invoice_number");
        Invoice i = new Invoice(loaded.get(Appointment.class, rs.getString("appointment_id")));
        db.query("SELECT * FROM fee WHERE invoice_number = ? ORDER BY rowid",
                        r -> new Fee(r.getString("description"), new BigDecimal(r.getString("amount"))), number)
                .forEach(f -> i.recordFee(f.description(), f.amount()));
        i.generate(number, date(rs, "date"));
        db.query("SELECT * FROM payment WHERE invoice_number = ? ORDER BY rowid",
                        r -> new Payment(LocalDate.parse(r.getString("date")), new BigDecimal(r.getString("amount")),
                                r.getString("payment_method")), number)
                .forEach(i::restore);
        return i;
    }

    @Override
    void saveLinks(Invoice i) throws SQLException {
        for (Fee f : i.getFees()) {
            db.execute("INSERT INTO fee VALUES (?, ?, ?)", i.getInvoiceNumber(), f.description(), f.amount().toPlainString());
        }
        for (Payment p : i.getPayments()) {
            db.execute("INSERT INTO payment VALUES (?, ?, ?, ?)", i.getInvoiceNumber(), p.date(),
                    p.amount().toPlainString(), p.paymentMethod());
        }
    }

    @Override
    void deleteLinks(Invoice i) throws SQLException {
        db.execute("DELETE FROM fee WHERE invoice_number = ?", i.getInvoiceNumber());
        db.execute("DELETE FROM payment WHERE invoice_number = ?", i.getInvoiceNumber());
    }
}
