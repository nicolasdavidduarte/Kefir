package com.kefir.ledger;

import com.kefir.entities.AccountingAccount;
import com.kefir.entities.JournalEntry;
import com.kefir.entities.JournalEntryLine;
import com.kefir.entities.Loan;
import com.kefir.entities.LoanInstallment;
import com.kefir.entities.User;
import com.kefir.enums.EntityName;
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
  private static final String CHARGE_OFF_EXPENSE_CODE = "5100";

  public JournalEntryService(
      JournalEntryRepository journalEntryRepository,
      AccountingAccountRepository accountingAccountRepository) {
    this.journalEntryRepository = journalEntryRepository;
    this.accountingAccountRepository = accountingAccountRepository;
  }

  @Transactional
  public JournalEntry recordDisbursement(Loan loan, User user) {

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
            loan.getAccount().getBank().getId()));

    lines.add(
        JournalEntryLine.create(
            accountingAccountCredit,
            loan.getCurrency().getIsoCode(),
            BigDecimal.ZERO,
            loan.getPrincipalAmount(),
            loan.getAccount().getAccountNumber(),
            loan.getAccount().getBank().getId(),
            loan.getAccount().getBank().getName(),
            loan.getAccount().getBank().getId()));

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

    return journalEntryRepository.save(entry);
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

    List<JournalEntryLine> lines = new ArrayList<>();
    lines.add(
        JournalEntryLine.create(
            customerDepositsAccount,
            currencyCode,
            installment.getTotalAmount(),
            BigDecimal.ZERO,
            accountNumber,
            bankId,
            bankName,
            null));

    if (installment.getPrincipalAmount().signum() > 0) {
      lines.add(
          JournalEntryLine.create(
              loansReceivableAccount,
              currencyCode,
              BigDecimal.ZERO,
              installment.getPrincipalAmount(),
              null,
              null,
              null,
              null));
    }

    if (installment.getInterestAmount().signum() > 0) {
      lines.add(
          JournalEntryLine.create(
              accruedInterestAccount,
              currencyCode,
              BigDecimal.ZERO,
              installment.getInterestAmount(),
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

  private AccountingAccount findAccount(String accountCode) {
    return accountingAccountRepository
        .findByAccountCode(accountCode)
        .orElseThrow(() -> new DomainException(DomainErrorCode.ACCOUNTING_ACCOUNT_NOT_FOUND));
  }

  @Transactional
  public JournalEntry recordChargeOff(Loan loan, User user) {
    BigDecimal remainingPrincipal =
        loan.getRemainingBalance() != null ? loan.getRemainingBalance() : BigDecimal.ZERO;
    BigDecimal accruedInterest =
        loan.getAccruedInterest() != null ? loan.getAccruedInterest() : BigDecimal.ZERO;
    BigDecimal totalWriteOff = remainingPrincipal.add(accruedInterest);

    if (totalWriteOff.signum() <= 0) {
      return null;
    }

    AccountingAccount chargeOffExpenseAccount = findAccount(CHARGE_OFF_EXPENSE_CODE);
    AccountingAccount loansReceivableAccount = findAccount(LOANS_RECEIVABLE_CODE);
    AccountingAccount accruedInterestAccount = findAccount(ACCRUED_INTEREST_RECEIVABLE_CODE);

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

    if (accruedInterest.signum() > 0) {
      lines.add(
          JournalEntryLine.create(
              accruedInterestAccount,
              currencyCode,
              BigDecimal.ZERO,
              accruedInterest,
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

    return journalEntryRepository.save(entry);
  }
}
