package com.kefir.events;

import com.kefir.entities.User;

public record LoanChargedOffEvent(Long loanId, String comments, User user) {}
