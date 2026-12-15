package com.kefir.events.loan;

import com.kefir.entities.User;

public record LoanChargedOffEvent(Long loanId, String comments, User user) {}
