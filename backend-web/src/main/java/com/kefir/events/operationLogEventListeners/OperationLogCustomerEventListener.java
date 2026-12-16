package com.kefir.events.operationLogEventListeners;

import com.kefir.entities.User;
import com.kefir.enums.EntityName;
import com.kefir.enums.LogOperation;
import com.kefir.events.customer.CustomerActivatedEvent;
import com.kefir.events.customer.CustomerCreatedEvent;
import com.kefir.events.customer.CustomerDeactivatedEvent;
import com.kefir.events.customer.CustomerUpdatedEvent;
import com.kefir.services.operationlog.OperationLogService;
import com.kefir.web.dtos.operationLog.OperationLogCommand;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class OperationLogCustomerEventListener {
  private final OperationLogService operationLogService;

  public OperationLogCustomerEventListener(OperationLogService operationLogService) {
    this.operationLogService = operationLogService;
  }

  @EventListener
  public void handleCustomerCreated(CustomerCreatedEvent event) {
    String comment = formatCustomerCreatedComment(event);
    recordCustomerOperation(LogOperation.CREATION, event.id(), comment, event.user());
  }

  @EventListener
  public void handleCustomerUpdated(CustomerUpdatedEvent event) {
    recordCustomerOperation(LogOperation.UPDATE, event.id(), event.comments(), event.user());
  }

  @EventListener
  public void handleCustomerActivated(CustomerActivatedEvent event) {
    recordCustomerOperation(LogOperation.ACTIVATE, event.id(), event.comments(), event.user());
  }

  @EventListener
  public void handleCustomerDeactivated(CustomerDeactivatedEvent event) {
    recordCustomerOperation(LogOperation.DEACTIVATION, event.id(), event.comments(), event.user());
  }

  private String formatCustomerCreatedComment(CustomerCreatedEvent event) {
    return """
    Customer successfully created with id %s - name: %s - customer type: %s - document type: %s - document number: %s - email: %s\
    """
        .formatted(
            event.id(),
            event.fullname(),
            event.customerType(),
            event.documentType(),
            event.documentNumber(),
            event.email());
  }

  private void recordCustomerOperation(
      LogOperation operation, Long customerId, String comment, User user) {
    operationLogService.log(
        new OperationLogCommand(operation, EntityName.CUSTOMER, customerId, comment, user));
  }
}
