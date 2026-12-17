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
import java.math.BigDecimal;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "journal_entry_line")
@NoArgsConstructor
@AllArgsConstructor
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
