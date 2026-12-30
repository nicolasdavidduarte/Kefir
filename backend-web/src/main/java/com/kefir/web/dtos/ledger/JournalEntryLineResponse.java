package com.kefir.web.dtos.ledger;

import com.kefir.entities.JournalEntryLine;
import java.math.BigDecimal;

public record JournalEntryLineResponse(
    Long id,
    Integer lineNumber,
    String accountNumber,
    String bankName,
    String currency,
    String accountingAccountName,
    BigDecimal debitAmount,
    BigDecimal creditAmount) {
  public static JournalEntryLineResponse fromEntity(JournalEntryLine line) {
    return new JournalEntryLineResponse(
        line.getId(),
        line.getLineNumber(),
        line.getAccountNumber(),
        line.getBank(),
        line.getCurrencyISOCode(),
        line.getAccountingAccountName(),
        line.getDebitAmount(),
        line.getCreditAmount());
  }
}
