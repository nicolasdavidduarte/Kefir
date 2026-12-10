package com.kefir.events;

import com.kefir.enums.EntityName;
import com.kefir.enums.LogOperation;
import com.kefir.services.operationlog.OperationLogService;
import com.kefir.web.dtos.operationLog.OperationLogCommand;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class OperationLogEventListener {
  private final OperationLogService operationLogService;

  public OperationLogEventListener(OperationLogService operationLogService) {
    this.operationLogService = operationLogService;
  }

  @EventListener
  public void handleLoanCreation(LoanCreatedEvent event) {
    String comment =
        """
        %s - CustomerId: %s - Principal amount: %s - Number of installments: %s\
        """
            .formatted(
                event.comments(),
                event.customerId(),
                event.principalAmount(),
                event.numberOfInstallments());

    operationLogService.log(
        new OperationLogCommand(
            LogOperation.CREATION, EntityName.LOAN, event.loanId(), comment, event.user()));
  }

  @EventListener
  public void handleLoanChargeOff(LoanChargedOffEvent event) {
    operationLogService.log(
        new OperationLogCommand(
            LogOperation.CHARGE_OFF,
            EntityName.LOAN,
            event.loanId(),
            event.comments(),
            event.user()));
  }

  @EventListener
  public void handleLoanApproved(LoanApprovedEvent event) {
    operationLogService.log(
        new OperationLogCommand(
            LogOperation.APPROVAL,
            EntityName.LOAN,
            event.loanId(),
            event.comments(),
            event.user()));
  }
}
