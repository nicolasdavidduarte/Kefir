package com.kefir.events;

import com.kefir.entities.User;

public record LoanApprovedEvent(Long loanId, String comments, User user) {}
