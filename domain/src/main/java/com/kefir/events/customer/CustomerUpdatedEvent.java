package com.kefir.events.customer;

import com.kefir.entities.User;

public record CustomerUpdatedEvent(Long id, String comments, User user) {}
