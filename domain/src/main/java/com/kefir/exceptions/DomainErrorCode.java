package com.kefir.exceptions;

import lombok.Getter;

@Getter
public enum DomainErrorCode {

  // LOAN
  LOAN_NOT_VALID("Loan is not in a valid state", DomainErrorType.BUSINESS_RULE),
  INVALID_AMOUNT("Amount must be positive", DomainErrorType.VALIDATION),
  INSUFFICIENT_FUNDS(
      "Account does not have the necessary funds to complete the operation",
      DomainErrorType.BUSINESS_RULE),
  INVALID_INSTALLMENTS(
      "The number of installments cannot be less than 1", DomainErrorType.BUSINESS_RULE),
  LOAN_ALREADY_ACCRUED("Loan has been already accrued today", DomainErrorType.BUSINESS_RULE),
  CURRENCY_MISMATCH(
      "Loan currency does not match with the account currency", DomainErrorType.BUSINESS_RULE),

  // ACCOUNT
  ACCOUNT_NOT_VALID("Account is not in a valid state", DomainErrorType.BUSINESS_RULE),
  ACCOUNT_NOT_VALID_FOR_CLOSURE("Account is not valid for closure", DomainErrorType.BUSINESS_RULE),

  // CUSTOMER
  CUSTOMER_NOT_VALID("Customer is not in a valid state", DomainErrorType.BUSINESS_RULE),

  // JOURNAL ENTRY
  INVALID_JOURNAL_ENTRY_LINES(
      "Journal entry must contain at least two valid lines", DomainErrorType.BUSINESS_RULE),
  UNBALANCED_JOURNAL_ENTRY(
      "Journal entry total debits must equal total credits", DomainErrorType.BUSINESS_RULE),
  JOURNAL_ENTRY_ALREADY_REVERSED(
      "Journal entry has already been reversed", DomainErrorType.BUSINESS_RULE),
  JOURNAL_ENTRY_NOT_POSTED(
      "Only posted journal entries can be reversed", DomainErrorType.BUSINESS_RULE),
  JOURNAL_ENTRY_CANNOT_REVERSE_REVERSAL(
      "A reversal journal entry cannot be reversed", DomainErrorType.BUSINESS_RULE),
  JOURNAL_ENTRY_CURRENCY_MISMATCH(
      "All journal entry lines must use the same currency", DomainErrorType.BUSINESS_RULE),
  ACCOUNTING_ACCOUNT_NOT_POSTABLE(
      "Accounting account is inactive or does not allow posting", DomainErrorType.BUSINESS_RULE),
  ACCOUNTING_ACCOUNT_NOT_FOUND("Accounting account not found", DomainErrorType.BUSINESS_RULE),
  INVALID_JOURNAL_ENTRY_TYPE(
      "Reversal journal entries can only be created by reversing an existing entry",
      DomainErrorType.BUSINESS_RULE);

  private final String message;
  private final DomainErrorType type;

  DomainErrorCode(String message, DomainErrorType type) {
    this.message = message;
    this.type = type;
  }
}
