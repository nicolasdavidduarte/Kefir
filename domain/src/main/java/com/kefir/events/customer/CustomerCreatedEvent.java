package com.kefir.events.customer;

import com.kefir.entities.User;

public record CustomerCreatedEvent(
    Long id,
    String fullname,
    String customerType,
    String documentType,
    String documentNumber,
    String email,
    String comments,
    User user) {}
