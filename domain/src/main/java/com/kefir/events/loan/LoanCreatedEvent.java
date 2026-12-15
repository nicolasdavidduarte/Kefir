package com.kefir.events.loan;

import com.kefir.entities.User;
import java.math.BigDecimal;

public record LoanCreatedEvent(
    Long loanId,
    Long customerId,
    BigDecimal principalAmount,
    Integer numberOfInstallments,
    String comments,
    User user) {}
