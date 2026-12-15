package com.kefir.events.operationLogEventListeners;

import com.kefir.entities.User;
import com.kefir.enums.EntityName;
import com.kefir.enums.LogOperation;
import com.kefir.events.loan.LoanApprovedEvent;
import com.kefir.events.loan.LoanChargedOffEvent;
import com.kefir.events.loan.LoanCreatedEvent;
import com.kefir.services.operationlog.OperationLogService;
import com.kefir.web.dtos.operationLog.OperationLogCommand;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class OperationLogLoanEventListener {
  private final OperationLogService operationLogService;

  public OperationLogLoanEventListener(OperationLogService operationLogService) {
    this.operationLogService = operationLogService;
  }

  @EventListener
  public void handleLoanCreated(LoanCreatedEvent event) {
    String comment = formatLoanCreatedComment(event);
    recordLoanOperation(LogOperation.CREATION, event.loanId(), comment, event.user());
  }

  @EventListener
  public void handleLoanChargedOff(LoanChargedOffEvent event) {
    recordLoanOperation(LogOperation.CHARGE_OFF, event.loanId(), event.comments(), event.user());
  }

  @EventListener
  public void handleLoanApproved(LoanApprovedEvent event) {
    recordLoanOperation(LogOperation.APPROVAL, event.loanId(), event.comments(), event.user());
  }

  private String formatLoanCreatedComment(LoanCreatedEvent event) {
    return """
    %s - CustomerId: %s - Principal amount: %s - Number of installments: %s\
    """
        .formatted(
            event.comments(),
            event.customerId(),
            event.principalAmount(),
            event.numberOfInstallments());
  }

  private void recordLoanOperation(LogOperation operation, Long loanId, String comment, User user) {
    operationLogService.log(
        new OperationLogCommand(operation, EntityName.LOAN, loanId, comment, user));
  }
}
