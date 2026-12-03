package ats.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

public record Payment(LocalDate date, BigDecimal amount, String paymentMethod) {
}
