package com.kefir.events.operationLogEventListeners

import com.kefir.entities.User
import com.kefir.enums.EntityName
import com.kefir.enums.LogOperation
import com.kefir.events.account.AccountClosedEvent
import com.kefir.events.account.AccountCreatedEvent
import com.kefir.events.account.AccountOpenedEvent
import com.kefir.events.account.AccountSuspendedEvent
import com.kefir.services.operationlog.OperationLogService
import com.kefir.web.dtos.operationLog.OperationLogCommand
import org.springframework.context.event.EventListener
import org.springframework.stereotype.Component

@Component
class OperationLogAccountEventListener(private val operationLogService: OperationLogService) {

    @EventListener
    fun handleAccountCreated(event: AccountCreatedEvent) {
        val comments = formatAccountCreatedComment(event)
        recordLoanOperation(LogOperation.CREATION, event.id, comments, event.user)
    }

    @EventListener
    fun handleAccountOpened(event: AccountOpenedEvent) {
        recordLoanOperation(LogOperation.OPENING, event.id, event.comments, event.user)
    }

    @EventListener
    fun handleAccountClosed(event: AccountClosedEvent) {
        recordLoanOperation(LogOperation.CLOSING, event.id, event.comments, event.user)
    }

    @EventListener
    fun handleAccountSuspended(event: AccountSuspendedEvent) {
        recordLoanOperation(LogOperation.SUSPENSION, event.id, event.comments, event.user)
    }

    private fun recordLoanOperation(operation: LogOperation, accountId: Long?, comment: String?, user: User) {
        operationLogService.log(
            OperationLogCommand(operation, EntityName.ACCOUNT, accountId, comment, user),
        )
    }

    private fun formatAccountCreatedComment(event: AccountCreatedEvent): String = "Account successfully created with id: ${event.accountNumber} - CustomerId: ${event.customerId} - Account Number: ${event.accountNumber} - Initial Balance: ${event.initialBalance} ${event.comments}"
}
