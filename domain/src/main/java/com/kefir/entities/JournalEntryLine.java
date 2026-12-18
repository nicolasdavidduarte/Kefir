package com.kefir.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import java.math.BigDecimal;
import java.util.Objects;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter(AccessLevel.PACKAGE)
@Entity
@Table(name = "journal_entry_line")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class JournalEntryLine {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "journal_entry_id", nullable = false)
  private JournalEntry journalEntry;

  @Column(name = "line_number", nullable = false)
  private Integer lineNumber;

  @Column(name = "account_number")
  private String accountNumber;

  @Column(name = "bank_id")
  private Integer bankId;

  @Column(name = "bank")
  private String bank;

  @Column(name = "bank_branch_number")
  private Integer bankBranchNumber;

  @Column(name = "currency_iso_code", nullable = false)
  private String currencyISOCode;

  @Column(name = "accounting_account_id", nullable = false)
  private Long accountingAccountId;

  @Column(name = "accounting_account_code", nullable = false)
  private String accountingAccountCode;

  @Column(name = "accounting_account_name", nullable = false)
  private String accountingAccountName;

  @Column(name = "debit_amount", nullable = false, precision = 19, scale = 4)
  private BigDecimal debitAmount;

  @Column(name = "credit_amount", nullable = false, precision = 19, scale = 4)
  private BigDecimal creditAmount;

  @Transient private AccountingAccount accountingAccount;

  public static JournalEntryLine create(
      AccountingAccount accountingAccount,
      String currencyISOCode,
      BigDecimal debitAmount,
      BigDecimal creditAmount,
      String accountNumber,
      Integer bankId,
      String bank,
      Integer bankBranchNumber) {
    Objects.requireNonNull(accountingAccount, "accountingAccount must not be null");

    JournalEntryLine line = new JournalEntryLine();
    line.accountingAccount = accountingAccount;
    line.accountingAccountId =
        accountingAccount.getId() != null ? accountingAccount.getId().longValue() : null;
    line.accountingAccountCode = accountingAccount.getAccountCode();
    line.accountingAccountName = accountingAccount.getName();
    line.currencyISOCode = currencyISOCode;
    line.debitAmount = debitAmount;
    line.creditAmount = creditAmount;
    line.accountNumber = accountNumber;
    line.bankId = bankId;
    line.bank = bank;
    line.bankBranchNumber = bankBranchNumber;
    return line;
  }

  JournalEntryLine copyForPosting(
      int lineNumber,
      String normalizedCurrency,
      BigDecimal normalizedDebit,
      BigDecimal normalizedCredit) {
    JournalEntryLine copy = new JournalEntryLine();
    copy.lineNumber = lineNumber;
    copy.accountNumber = this.accountNumber;
    copy.bankId = this.bankId;
    copy.bank = this.bank;
    copy.bankBranchNumber = this.bankBranchNumber;
    copy.currencyISOCode = normalizedCurrency;
    copy.accountingAccountId = this.accountingAccountId;
    copy.accountingAccountCode = this.accountingAccountCode;
    copy.accountingAccountName = this.accountingAccountName;
    copy.debitAmount = normalizedDebit;
    copy.creditAmount = normalizedCredit;
    copy.accountingAccount = this.accountingAccount;
    return copy;
  }

  @Override
  public String toString() {
    String journalEntryId = journalEntry != null ? String.valueOf(journalEntry.getId()) : "null";
    return "Id: "
        + id
        + " / Journal entry id: "
        + journalEntryId
        + " / Line number: "
        + lineNumber
        + " / Debit amount: "
        + debitAmount
        + " / Credit amount: "
        + creditAmount;
  }

  public JournalEntryLine reverseLine() {
    JournalEntryLine reversed = new JournalEntryLine();

    reversed.setLineNumber(this.lineNumber);
    reversed.setAccountNumber(this.accountNumber);
    reversed.setBankId(this.bankId);
    reversed.setBank(this.bank);
    reversed.setBankBranchNumber(this.bankBranchNumber);
    reversed.setCurrencyISOCode(this.currencyISOCode);
    reversed.setAccountingAccountId(this.accountingAccountId);
    reversed.setAccountingAccountCode(this.accountingAccountCode);
    reversed.setAccountingAccountName(this.accountingAccountName);

    reversed.setDebitAmount(this.creditAmount);
    reversed.setCreditAmount(this.debitAmount);

    return reversed;
  }
}
