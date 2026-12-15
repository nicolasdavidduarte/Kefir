package com.kefir.events.account

import com.kefir.entities.User
import java.math.BigDecimal

data class AccountCreatedEvent(
    val id: Long,
    val type: String,
    val customerId: Long,
    val accountNumber: String,
    val initialBalance: BigDecimal,
    val comments: String,
    val user: User,
)
