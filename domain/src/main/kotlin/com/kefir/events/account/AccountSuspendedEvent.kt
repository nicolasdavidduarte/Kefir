package com.kefir.events.account

import com.kefir.entities.User

data class AccountSuspendedEvent(
    val id: Long,
    val comments: String,
    val user: User,
)
