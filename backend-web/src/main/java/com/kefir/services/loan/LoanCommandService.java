package com.kefir.services.loan;

import com.kefir.config.security.AuthService;
import com.kefir.entities.*;
import com.kefir.events.loan.LoanApprovedEvent;
import com.kefir.events.loan.LoanChargedOffEvent;
import com.kefir.events.loan.LoanCreatedEvent;
import com.kefir.exceptions.ApiException;
import com.kefir.exceptions.ErrorCode;
import com.kefir.ledger.JournalEntryService;
import com.kefir.persistence.repositories.AccountRepository;
import com.kefir.persistence.repositories.CustomerRepository;
import com.kefir.persistence.repositories.LoanRepository;
import com.kefir.services.account.AccountCommandService;
import com.kefir.services.amortizationtype.AmortizationTypeService;
import com.kefir.services.currency.CurrencyService;
import com.kefir.services.loanInstallment.LoanInstallmentService;
import com.kefir.services.loantype.LoanTypeService;
import com.kefir.services.user.UserService;
import com.kefir.web.dtos.loan.LoanChargeOffRequest;
import com.kefir.web.dtos.loan.LoanRequest;
import com.kefir.web.dtos.loan.LoanResponse;
import io.micrometer.core.instrument.MeterRegistry;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class LoanCommandService {

  private final LoanRepository loanRepository;
  private final LoanInstallmentService loanInstallmentService;
  private final AccountRepository accountRepository;
  private final AccountCommandService accountCommandService;
  private final AuthService authService;
  private final UserService userService;
  private final MeterRegistry registry;
  private final CustomerRepository customerRepository;
  private final LoanTypeService loanTypeService;
  private final CurrencyService currencyService;
  private final AmortizationTypeService amortizationTypeService;
  private final ApplicationEventPublisher applicationEventPublisher;
  private final JournalEntryService journalEntryService;

  public LoanCommandService(
      LoanRepository loanRepository,
      LoanInstallmentService loanInstallmentService,
      AccountRepository accountRepository,
      AccountCommandService accountCommandService,
      AuthService authService,
      MeterRegistry registry,
      CustomerRepository customerRepository,
      LoanTypeService loanTypeService,
      CurrencyService currencyService,
      UserService userService,
      AmortizationTypeService amortizationTypeService,
      ApplicationEventPublisher applicationEventPublisher,
      JournalEntryService journalEntryService) {
    this.loanRepository = loanRepository;
    this.accountRepository = accountRepository;
    this.registry = registry;
    this.authService = authService;
    this.loanInstallmentService = loanInstallmentService;
    this.customerRepository = customerRepository;
    this.loanTypeService = loanTypeService;
    this.currencyService = currencyService;
    this.userService = userService;
    this.amortizationTypeService = amortizationTypeService;
    this.accountCommandService = accountCommandService;
    this.applicationEventPublisher = applicationEventPublisher;
    this.journalEntryService = journalEntryService;
  }

  @Transactional
  public LoanResponse create(LoanRequest loanRequest) {

    boolean success = false;

    try {

      Customer customer =
          customerRepository
              .findById(loanRequest.customerId())
              .orElseThrow(() -> new ApiException(ErrorCode.CUSTOMER_NOT_FOUND));
      if (!customer.isActive()) throw new ApiException(ErrorCode.CUSTOMER_NOT_VALID);

      Account account =
          accountRepository
              .findByIdAndCustomerId(loanRequest.accountId(), loanRequest.customerId())
              .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_NOT_FOUND));
      if (!account.isActive()) throw new ApiException(ErrorCode.ACCOUNT_NOT_VALID);

      User user = userService.getById(authService.getCurrentUserId());

      LoanType loanType = loanTypeService.getByNameIgnoringCase(loanRequest.loanType());

      AmortizationType amortizationType =
          amortizationTypeService.getByNameIgnoringCase(loanRequest.amortizationType());

      Currency currency = currencyService.getByIsoCode(loanRequest.currencyIsoCode());

      Loan loan =
          Loan.create(
              customer,
              account,
              loanType,
              amortizationType,
              loanRequest.principalAmount(),
              currency,
              loanRequest.numberOfInstallments(),
              loanRequest.externalId(),
              user);

      loanRepository.save(loan);

      List<LoanInstallment> loanInstallments =
          loanInstallmentService.createInstallmentsSchedule(loan);

      loan.initializeFinancialAmounts(loanInstallments);

      applicationEventPublisher.publishEvent(
          new LoanCreatedEvent(
              loan.getId(),
              customer.getId(),
              loan.getPrincipalAmount(),
              loan.getNumberOfInstallments(),
              "Loan successfully created",
              user));

      log.info("Loan successfully created - id: {}", loan);

      success = true;

      return LoanResponse.fromEntity(loan);

    } finally {
      registry.counter("loan.created", "status", success ? "success" : "error").increment();
    }
  }

  @Transactional
  public LoanResponse approve(Long id) {
    Account account = accountCommandService.getByLoanIdForUpdate(id);
    account.isActive();

    Loan loan =
        loanRepository
            .findByIdForUpdate(id)
            .orElseThrow(() -> new ApiException(ErrorCode.LOAN_NOT_FOUND));

    User user = userService.getById(authService.getCurrentUserId());

    loan.approve(user);

    account.addBalance(loan.getPrincipalAmount(), user);

    journalEntryService.recordDisbursement(loan, user);

    applicationEventPublisher.publishEvent(
        new LoanApprovedEvent(loan.getId(), "Loan successfully approved", user));

    return LoanResponse.fromEntity(loan);
  }

  @Transactional
  public LoanResponse chargeOff(Long id, LoanChargeOffRequest chargeOffRequest) {
    Loan loan =
        loanRepository
            .findByIdForUpdate(id)
            .orElseThrow(() -> new ApiException(ErrorCode.LOAN_NOT_FOUND));

    User user = userService.getById(authService.getCurrentUserId());

    loan.chargeOff(user);

    loanInstallmentService.updateInstallmentsForChargeOff(id, user);

    journalEntryService.recordChargeOff(loan, user);

    applicationEventPublisher.publishEvent(
        new LoanChargedOffEvent(loan.getId(), chargeOffRequest.reason(), user));

    return LoanResponse.fromEntity(loan);
  }
}
