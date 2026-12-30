package com.kefir.ledger;

import com.kefir.entities.AccountingAccount;
import com.kefir.entities.JournalEntry;
import com.kefir.entities.JournalEntryLine;
import com.kefir.entities.Loan;
import com.kefir.entities.LoanInstallment;
import com.kefir.entities.User;
import com.kefir.enums.EntityName;
import com.kefir.enums.JournalEntryStatus;
import com.kefir.enums.JournalEntryType;
import com.kefir.exceptions.DomainErrorCode;
import com.kefir.exceptions.DomainException;
import com.kefir.persistence.repositories.AccountingAccountRepository;
import com.kefir.persistence.repositories.JournalEntryRepository;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class JournalEntryService {

  private final JournalEntryRepository journalEntryRepository;
  private final AccountingAccountRepository accountingAccountRepository;

  private static final String LOANS_RECEIVABLE_CODE = "1100";
  private static final String ACCRUED_INTEREST_RECEIVABLE_CODE = "1110";
  private static final String CUSTOMER_DEPOSITS_CODE = "2100";
  private static final String LOAN_INTEREST_INCOME_CODE = "4100";
  private static final String CHARGE_OFF_EXPENSE_CODE = "5100";
  private static final BigDecimal MAX_PRINCIPAL_ROUNDING_DIFFERENCE = new BigDecimal("0.01");

  public JournalEntryService(
      JournalEntryRepository journalEntryRepository,
      AccountingAccountRepository accountingAccountRepository) {
    this.journalEntryRepository = journalEntryRepository;
    this.accountingAccountRepository = accountingAccountRepository;
  }

  @Transactional
  public void recordDisbursement(Loan loan, User user) {

    List<JournalEntryLine> lines = new ArrayList<>();

    AccountingAccount accountingAccountDebit =
        accountingAccountRepository
            .findByAccountCode(LOANS_RECEIVABLE_CODE)
            .orElseThrow(() -> new DomainException(DomainErrorCode.ACCOUNTING_ACCOUNT_NOT_FOUND));
    AccountingAccount accountingAccountCredit =
        accountingAccountRepository
            .findByAccountCode(CUSTOMER_DEPOSITS_CODE)
            .orElseThrow(() -> new DomainException(DomainErrorCode.ACCOUNTING_ACCOUNT_NOT_FOUND));

    lines.add(
        JournalEntryLine.create(
            accountingAccountDebit,
            loan.getCurrency().getIsoCode(),
            loan.getPrincipalAmount(),
            BigDecimal.ZERO,
            loan.getAccount().getAccountNumber(),
            loan.getAccount().getBank().getId(),
            loan.getAccount().getBank().getName(),
            null));

    lines.add(
        JournalEntryLine.create(
            accountingAccountCredit,
            loan.getCurrency().getIsoCode(),
            BigDecimal.ZERO,
            loan.getPrincipalAmount(),
            loan.getAccount().getAccountNumber(),
            loan.getAccount().getBank().getId(),
            loan.getAccount().getBank().getName(),
            null));

    JournalEntry entry =
        JournalEntry.post(
            JournalEntryType.DISBURSEMENT,
            loan.getCustomer(),
            EntityName.LOAN,
            loan.getId(),
            "Loan successfully disbursed",
            OffsetDateTime.now(),
            user,
            lines);

    journalEntryRepository.save(entry);
  }

  @Transactional
  public void reconcileAccruedInterestForPayment(
      Loan loan, LoanInstallment installment, User user) {
    BigDecimal interestToSettle =
        installment.getTotalAmount().subtract(installment.getPrincipalAmount());
    if (interestToSettle.signum() <= 0) {
      return;
    }

    BigDecimal outstandingAccruedInterest =
        journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
            EntityName.LOAN.name(),
            loan.getId(),
            List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
            ACCRUED_INTEREST_RECEIVABLE_CODE);

    BigDecimal currentReceivable =
        outstandingAccruedInterest != null && outstandingAccruedInterest.signum() > 0
            ? outstandingAccruedInterest
            : BigDecimal.ZERO;

    BigDecimal shortfall = interestToSettle.subtract(currentReceivable);
    if (shortfall.signum() > 0) {
      recordInterestAccrual(loan, shortfall, user);
    }
  }

  @Transactional
  public JournalEntry recordInstallmentPayment(Loan loan, LoanInstallment installment, User user) {
    AccountingAccount customerDepositsAccount = findAccount(CUSTOMER_DEPOSITS_CODE);
    AccountingAccount loansReceivableAccount = findAccount(LOANS_RECEIVABLE_CODE);
    AccountingAccount accruedInterestAccount = findAccount(ACCRUED_INTEREST_RECEIVABLE_CODE);

    String currencyCode = loan.getCurrency().getIsoCode();
    String accountNumber = loan.getAccount().getAccountNumber();
    Integer bankId = loan.getAccount().getBank().getId();
    String bankName = loan.getAccount().getBank().getName();

    BigDecimal totalAmount = installment.getTotalAmount();
    BigDecimal principalAmount = installment.getPrincipalAmount();
    BigDecimal interestOrResidual = totalAmount.subtract(principalAmount);

    List<JournalEntryLine> lines = new ArrayList<>();
    lines.add(
        JournalEntryLine.create(
            customerDepositsAccount,
            currencyCode,
            totalAmount,
            BigDecimal.ZERO,
            accountNumber,
            bankId,
            bankName,
            null));

    if (principalAmount.signum() > 0) {
      lines.add(
          JournalEntryLine.create(
              loansReceivableAccount,
              currencyCode,
              BigDecimal.ZERO,
              principalAmount,
              null,
              null,
              null,
              null));
    }

    if (interestOrResidual.signum() > 0) {
      lines.add(
          JournalEntryLine.create(
              accruedInterestAccount,
              currencyCode,
              BigDecimal.ZERO,
              interestOrResidual,
              null,
              null,
              null,
              null));
    } else if (interestOrResidual.signum() < 0) {
      lines.add(
          JournalEntryLine.create(
              accruedInterestAccount,
              currencyCode,
              interestOrResidual.abs(),
              BigDecimal.ZERO,
              null,
              null,
              null,
              null));
    }

    JournalEntry entry =
        JournalEntry.post(
            JournalEntryType.PAYMENT,
            loan.getCustomer(),
            EntityName.LOAN,
            loan.getId(),
            "Loan installment #" + installment.getNumber() + " payment",
            OffsetDateTime.now(),
            user,
            lines);

    return journalEntryRepository.save(entry);
  }

  @Transactional
  public void reconcileFinalPrincipalSettlement(Loan loan, User user) {
    if (!hasPostedDisbursement(loan)) {
      recordDisbursement(loan, user);
    }

    BigDecimal residualPrincipal =
        journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
            EntityName.LOAN.name(),
            loan.getId(),
            List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
            LOANS_RECEIVABLE_CODE);

    if (residualPrincipal == null
        || residualPrincipal.abs().compareTo(MAX_PRINCIPAL_ROUNDING_DIFFERENCE) > 0
        || residualPrincipal.signum() == 0) {
      return;
    }

    AccountingAccount loansReceivableAccount = findAccount(LOANS_RECEIVABLE_CODE);
    AccountingAccount interestIncomeAccount = findAccount(LOAN_INTEREST_INCOME_CODE);
    String currencyCode = loan.getCurrency().getIsoCode();
    BigDecimal adjustmentAmount = residualPrincipal.abs();

    List<JournalEntryLine> lines = new ArrayList<>();
    if (residualPrincipal.signum() > 0) {
      lines.add(
          JournalEntryLine.create(
              interestIncomeAccount,
              currencyCode,
              adjustmentAmount,
              BigDecimal.ZERO,
              null,
              null,
              null,
              null));
      lines.add(
          JournalEntryLine.create(
              loansReceivableAccount,
              currencyCode,
              BigDecimal.ZERO,
              adjustmentAmount,
              null,
              null,
              null,
              null));
    } else {
      lines.add(
          JournalEntryLine.create(
              loansReceivableAccount,
              currencyCode,
              adjustmentAmount,
              BigDecimal.ZERO,
              null,
              null,
              null,
              null));
      lines.add(
          JournalEntryLine.create(
              interestIncomeAccount,
              currencyCode,
              BigDecimal.ZERO,
              adjustmentAmount,
              null,
              null,
              null,
              null));
    }

    JournalEntry entry =
        JournalEntry.post(
            JournalEntryType.PAYMENT,
            loan.getCustomer(),
            EntityName.LOAN,
            loan.getId(),
            "Final installment principal rounding adjustment for loan #" + loan.getId(),
            OffsetDateTime.now(),
            user,
            lines);

    journalEntryRepository.save(entry);
  }

  @Transactional
  public void reconcileFinalAccruedInterestSettlement(Loan loan, User user) {
    BigDecimal residualAccruedInterest =
        journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
            EntityName.LOAN.name(),
            loan.getId(),
            List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
            ACCRUED_INTEREST_RECEIVABLE_CODE);

    if (residualAccruedInterest == null || residualAccruedInterest.signum() == 0) {
      return;
    }

    AccountingAccount accruedInterestAccount = findAccount(ACCRUED_INTEREST_RECEIVABLE_CODE);
    AccountingAccount interestIncomeAccount = findAccount(LOAN_INTEREST_INCOME_CODE);
    String currencyCode = loan.getCurrency().getIsoCode();
    BigDecimal adjustmentAmount = residualAccruedInterest.abs();

    List<JournalEntryLine> lines = new ArrayList<>();
    if (residualAccruedInterest.signum() > 0) {
      lines.add(
          JournalEntryLine.create(
              interestIncomeAccount,
              currencyCode,
              adjustmentAmount,
              BigDecimal.ZERO,
              null,
              null,
              null,
              null));
      lines.add(
          JournalEntryLine.create(
              accruedInterestAccount,
              currencyCode,
              BigDecimal.ZERO,
              adjustmentAmount,
              null,
              null,
              null,
              null));
    } else {
      lines.add(
          JournalEntryLine.create(
              accruedInterestAccount,
              currencyCode,
              adjustmentAmount,
              BigDecimal.ZERO,
              null,
              null,
              null,
              null));
      lines.add(
          JournalEntryLine.create(
              interestIncomeAccount,
              currencyCode,
              BigDecimal.ZERO,
              adjustmentAmount,
              null,
              null,
              null,
              null));
    }

    JournalEntry entry =
        JournalEntry.post(
            JournalEntryType.PAYMENT,
            loan.getCustomer(),
            EntityName.LOAN,
            loan.getId(),
            "Final installment accrued interest settlement for loan #" + loan.getId(),
            OffsetDateTime.now(),
            user,
            lines);

    journalEntryRepository.save(entry);
  }

  private boolean hasPostedDisbursement(Loan loan) {
    return journalEntryRepository.existsByEntityTypeAndEntityIdAndEntryTypeAndStatus(
        EntityName.LOAN.name(),
        loan.getId(),
        JournalEntryType.DISBURSEMENT.name(),
        JournalEntryStatus.POSTED);
  }

  private AccountingAccount findAccount(String accountCode) {
    return accountingAccountRepository
        .findByAccountCode(accountCode)
        .orElseThrow(() -> new DomainException(DomainErrorCode.ACCOUNTING_ACCOUNT_NOT_FOUND));
  }

  @Transactional
  public void recordChargeOff(Loan loan, User user) {
    BigDecimal remainingPrincipal =
        loan.getRemainingBalance() != null ? loan.getRemainingBalance() : BigDecimal.ZERO;
    BigDecimal netAccruedInterest =
        journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
            EntityName.LOAN.name(),
            loan.getId(),
            List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
            ACCRUED_INTEREST_RECEIVABLE_CODE);
    BigDecimal outstandingAccruedInterest =
        netAccruedInterest != null && netAccruedInterest.signum() > 0
            ? netAccruedInterest
            : BigDecimal.ZERO;

    BigDecimal totalWriteOff = remainingPrincipal.add(outstandingAccruedInterest);
    if (totalWriteOff.signum() <= 0) {
      return;
    }

    AccountingAccount chargeOffExpenseAccount = findAccount(CHARGE_OFF_EXPENSE_CODE);
    AccountingAccount loansReceivableAccount = findAccount(LOANS_RECEIVABLE_CODE);

    String currencyCode = loan.getCurrency().getIsoCode();

    List<JournalEntryLine> lines = new ArrayList<>();
    lines.add(
        JournalEntryLine.create(
            chargeOffExpenseAccount,
            currencyCode,
            totalWriteOff,
            BigDecimal.ZERO,
            null,
            null,
            null,
            null));

    if (remainingPrincipal.signum() > 0) {
      lines.add(
          JournalEntryLine.create(
              loansReceivableAccount,
              currencyCode,
              BigDecimal.ZERO,
              remainingPrincipal,
              null,
              null,
              null,
              null));
    }

    if (outstandingAccruedInterest.signum() > 0) {
      AccountingAccount accruedInterestAccount = findAccount(ACCRUED_INTEREST_RECEIVABLE_CODE);
      lines.add(
          JournalEntryLine.create(
              accruedInterestAccount,
              currencyCode,
              BigDecimal.ZERO,
              outstandingAccruedInterest,
              null,
              null,
              null,
              null));
    }

    JournalEntry entry =
        JournalEntry.post(
            JournalEntryType.CHARGE_OFF,
            loan.getCustomer(),
            EntityName.LOAN,
            loan.getId(),
            "Loan #" + loan.getId() + " charge-off",
            OffsetDateTime.now(),
            user,
            lines);

    journalEntryRepository.save(entry);
  }

  @Transactional
  public void recordInterestAccrual(Loan loan, BigDecimal interestAmount, User user) {
    if (interestAmount == null || interestAmount.signum() <= 0) {
      return;
    }

    AccountingAccount accruedInterestAccount = findAccount(ACCRUED_INTEREST_RECEIVABLE_CODE);
    AccountingAccount interestIncomeAccount = findAccount(LOAN_INTEREST_INCOME_CODE);

    String currencyCode = loan.getCurrency().getIsoCode();

    List<JournalEntryLine> lines = new ArrayList<>();
    lines.add(
        JournalEntryLine.create(
            accruedInterestAccount,
            currencyCode,
            interestAmount,
            BigDecimal.ZERO,
            null,
            null,
            null,
            null));

    lines.add(
        JournalEntryLine.create(
            interestIncomeAccount,
            currencyCode,
            BigDecimal.ZERO,
            interestAmount,
            null,
            null,
            null,
            null));

    JournalEntry entry =
        JournalEntry.post(
            JournalEntryType.ACCRUAL,
            loan.getCustomer(),
            EntityName.LOAN,
            loan.getId(),
            "Daily interest accrual for loan #" + loan.getId(),
            OffsetDateTime.now(),
            user,
            lines);

    journalEntryRepository.save(entry);
  }
}
