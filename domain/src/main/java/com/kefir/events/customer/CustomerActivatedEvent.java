package com.kefir.events.customer;

import com.kefir.entities.User;

public record CustomerActivatedEvent(Long id, String comments, User user) {}
