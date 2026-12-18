package com.kefir.entities;

import com.kefir.enums.EntityName;
import com.kefir.enums.JournalEntryStatus;
import com.kefir.enums.JournalEntryType;
import com.kefir.exceptions.DomainErrorCode;
import com.kefir.exceptions.DomainException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter(AccessLevel.PRIVATE)
@Entity
@Table(name = "journal_entry")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public class JournalEntry {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "entry_type", nullable = false)
  private String entryType;

  @Column(name = "customer_name", nullable = false)
  private String customerName;

  @Column(name = "customer_document_type", nullable = false)
  private String customerDocumentType;

  @Column(name = "customer_document_number", nullable = false)
  private String customerDocumentNumber;

  @Column(name = "entity_type")
  private String entityType;

  @Column(name = "entity_id")
  private Long entityId;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false)
  private JournalEntryStatus status;

  @OneToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "reversal_of_entry_id")
  private JournalEntry reversalOfEntry;

  @OneToOne(
      mappedBy = "reversalOfEntry",
      cascade = {CascadeType.PERSIST, CascadeType.MERGE})
  private JournalEntry reversedByEntry;

  @Column(name = "comments")
  private String comments;

  @Column(name = "operation_date", nullable = false)
  private OffsetDateTime operationDate;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "created_by", nullable = false)
  private User createdBy;

  @Column(name = "posted_at")
  private OffsetDateTime postedAt;

  @OneToMany(
      mappedBy = "journalEntry",
      cascade = {CascadeType.PERSIST, CascadeType.MERGE})
  private List<JournalEntryLine> lines = new ArrayList<>();

  @Override
  public String toString() {
    return "Id: "
        + id
        + " / Entry type: "
        + entryType
        + " / Entry id: "
        + entityId
        + " / Customer document type: "
        + customerDocumentType
        + " / Customer document number: "
        + customerDocumentNumber
        + " / comments: "
        + comments;
  }

  public List<JournalEntryLine> getLines() {
    return Collections.unmodifiableList(lines);
  }

  private void addLine(JournalEntryLine line) {
    if (this.status == JournalEntryStatus.POSTED || this.status == JournalEntryStatus.REVERSED) {
      throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
    }
    if (line == null || line.getJournalEntry() != null) {
      throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
    }
    lines.add(line);
    line.setJournalEntry(this);
  }

  public static JournalEntry post(
      JournalEntryType entryType,
      Customer customer,
      EntityName entityType,
      Long entityId,
      String comments,
      OffsetDateTime operationDate,
      User createdBy,
      List<JournalEntryLine> lines) {

    Objects.requireNonNull(entryType, "entryType must not be null");
    Objects.requireNonNull(customer, "customer must not be null");
    Objects.requireNonNull(createdBy, "createdBy must not be null");

    if (entryType == JournalEntryType.REVERSAL) {
      throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_TYPE);
    }

    if (lines == null || lines.size() < 2) {
      throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
    }

    BigDecimal totalDebits = BigDecimal.ZERO;
    BigDecimal totalCredits = BigDecimal.ZERO;
    List<JournalEntryLine> validatedLines = new ArrayList<>(lines.size());
    Set<JournalEntryLine> seenLines = Collections.newSetFromMap(new IdentityHashMap<>());
    String entryCurrency = null;

    for (int i = 0; i < lines.size(); i++) {
      JournalEntryLine line = lines.get(i);
      if (line == null
          || line.getJournalEntry() != null
          || !seenLines.add(line)
          || line.getDebitAmount() == null
          || line.getCreditAmount() == null) {
        throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
      }

      validatePostingAccount(line);

      String lineCurrency = normalizeCurrency(line.getCurrencyISOCode());
      if (entryCurrency == null) {
        entryCurrency = lineCurrency;
      } else if (!entryCurrency.equals(lineCurrency)) {
        throw new DomainException(DomainErrorCode.JOURNAL_ENTRY_CURRENCY_MISMATCH);
      }

      int debitSign = line.getDebitAmount().signum();
      int creditSign = line.getCreditAmount().signum();
      if (debitSign < 0 || creditSign < 0 || debitSign == creditSign) {
        throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
      }

      BigDecimal debitAmount = requireExactScaleFour(line.getDebitAmount());
      BigDecimal creditAmount = requireExactScaleFour(line.getCreditAmount());

      JournalEntryLine ownedLine =
          line.copyForPosting(i + 1, lineCurrency, debitAmount, creditAmount);
      totalDebits = totalDebits.add(debitAmount);
      totalCredits = totalCredits.add(creditAmount);
      validatedLines.add(ownedLine);
    }

    if (totalDebits.signum() <= 0 || totalDebits.compareTo(totalCredits) != 0) {
      throw new DomainException(DomainErrorCode.UNBALANCED_JOURNAL_ENTRY);
    }

    OffsetDateTime now = OffsetDateTime.now();

    JournalEntry entry = new JournalEntry();
    entry.setEntryType(entryType.name());
    entry.setCustomerName(customer.getFullname());
    entry.setCustomerDocumentType(customer.getDocumentType().getName());
    entry.setCustomerDocumentNumber(customer.getDocumentNumber());
    entry.setEntityType(entityType != null ? entityType.name() : null);
    entry.setEntityId(entityId);
    entry.setComments(comments);
    entry.setOperationDate(operationDate != null ? operationDate : now);
    entry.setCreatedAt(now);
    entry.setCreatedBy(createdBy);
    validatedLines.forEach(entry::addLine);
    entry.setStatus(JournalEntryStatus.POSTED);
    entry.setPostedAt(now);

    return entry;
  }

  public JournalEntry reverse(User createdBy, String comments) {
    Objects.requireNonNull(createdBy, "createdBy must not be null");

    if (this.status == JournalEntryStatus.REVERSED || this.reversedByEntry != null) {
      throw new DomainException(DomainErrorCode.JOURNAL_ENTRY_ALREADY_REVERSED);
    }

    if (this.status != JournalEntryStatus.POSTED) {
      throw new DomainException(DomainErrorCode.JOURNAL_ENTRY_NOT_POSTED);
    }

    if (JournalEntryType.REVERSAL.name().equals(this.entryType) || this.reversalOfEntry != null) {
      throw new DomainException(DomainErrorCode.JOURNAL_ENTRY_CANNOT_REVERSE_REVERSAL);
    }

    if (this.lines == null || this.lines.size() < 2) {
      throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
    }

    BigDecimal totalDebits = BigDecimal.ZERO;
    BigDecimal totalCredits = BigDecimal.ZERO;
    for (JournalEntryLine line : this.lines) {
      if (line == null || line.getDebitAmount() == null || line.getCreditAmount() == null) {
        throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
      }
      totalDebits = totalDebits.add(line.getDebitAmount());
      totalCredits = totalCredits.add(line.getCreditAmount());
    }
    if (totalDebits.signum() <= 0 || totalDebits.compareTo(totalCredits) != 0) {
      throw new DomainException(DomainErrorCode.UNBALANCED_JOURNAL_ENTRY);
    }

    JournalEntry reversedEntry = createReversedEntry(createdBy, comments);
    this.reversedByEntry = reversedEntry;
    this.setStatus(JournalEntryStatus.REVERSED);

    return reversedEntry;
  }

  private JournalEntry createReversedEntry(User createdBy, String comments) {
    OffsetDateTime now = OffsetDateTime.now();

    JournalEntry reversedEntry = new JournalEntry();
    reversedEntry.setEntryType(JournalEntryType.REVERSAL.name());
    reversedEntry.setCustomerName(this.customerName);
    reversedEntry.setReversalOfEntry(this);
    reversedEntry.setCustomerDocumentType(this.customerDocumentType);
    reversedEntry.setCustomerDocumentNumber(this.customerDocumentNumber);
    reversedEntry.setEntityType(this.entityType);
    reversedEntry.setEntityId(this.entityId);
    reversedEntry.setComments(comments);
    reversedEntry.setOperationDate(now);
    reversedEntry.setCreatedAt(now);
    reversedEntry.setCreatedBy(createdBy);
    this.lines.stream().map(JournalEntryLine::reverseLine).forEach(reversedEntry::addLine);
    reversedEntry.setStatus(JournalEntryStatus.POSTED);
    reversedEntry.setPostedAt(now);

    return reversedEntry;
  }

  private static void validatePostingAccount(JournalEntryLine line) {
    AccountingAccount account = line.getAccountingAccount();
    if (account == null || !account.canPost() || account.getId() == null) {
      throw new DomainException(DomainErrorCode.ACCOUNTING_ACCOUNT_NOT_POSTABLE);
    }
    if (!Objects.equals(line.getAccountingAccountId(), account.getId().longValue())
        || !Objects.equals(line.getAccountingAccountCode(), account.getAccountCode())
        || !Objects.equals(line.getAccountingAccountName(), account.getName())) {
      throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
    }
  }

  private static String normalizeCurrency(String currencyISOCode) {
    if (currencyISOCode == null || currencyISOCode.isBlank()) {
      throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
    }
    return currencyISOCode.trim().toUpperCase(Locale.ROOT);
  }

  private static BigDecimal requireExactScaleFour(BigDecimal amount) {
    try {
      return amount.setScale(4, RoundingMode.UNNECESSARY);
    } catch (ArithmeticException ex) {
      throw new DomainException(DomainErrorCode.INVALID_JOURNAL_ENTRY_LINES);
    }
  }
}
