package ats.catalog;

import ats.domain.Invoice;

import java.util.LinkedHashMap;
import java.util.Map;

/** The generated invoices by number. */
public class InvoiceRegistry {
    private final Map<String, Invoice> invoices = new LinkedHashMap<>();

    public void add(Invoice i) {
        invoices.put(i.getInvoiceNumber(), i);
    }

    public Invoice findByNumber(String invoiceNumber) {
        return invoiceNumber == null ? null : invoices.get(invoiceNumber.trim().toUpperCase());
    }
}
