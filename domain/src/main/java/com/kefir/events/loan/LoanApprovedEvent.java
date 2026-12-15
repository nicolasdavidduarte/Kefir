package com.kefir.events.loan;

import com.kefir.entities.User;

public record LoanApprovedEvent(Long loanId, String comments, User user) {}
