package com.kefir.events.customer;

import com.kefir.entities.User;

public record CustomerDeactivatedEvent(Long id, String comments, User user) {}
