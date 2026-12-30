package com.kefir.web.dtos.ledger;

import com.kefir.entities.JournalEntry;
import com.kefir.enums.JournalEntryStatus;
import java.time.OffsetDateTime;
import java.util.List;

public record JournalEntryResponse(
    Long id,
    String entryType,
    String customerName,
    String customerDocumentType,
    String customerDocumentNumber,
    String entityType,
    JournalEntryStatus status,
    Long reversalOfEntry,
    String comments,
    OffsetDateTime operationDate,
    OffsetDateTime createdAt,
    OffsetDateTime postedAt,
    List<JournalEntryLineResponse> lines) {
  public static JournalEntryResponse fromEntity(JournalEntry entry) {
    return new JournalEntryResponse(
        entry.getId(),
        entry.getEntryType(),
        entry.getCustomerName(),
        entry.getCustomerDocumentType(),
        entry.getCustomerDocumentNumber(),
        entry.getEntityType(),
        entry.getStatus(),
        entry.getReversalOfEntry() != null ? entry.getReversalOfEntry().getId() : null,
        entry.getComments(),
        entry.getOperationDate(),
        entry.getCreatedAt(),
        entry.getPostedAt(),
        entry.getLines().stream().map(JournalEntryLineResponse::fromEntity).toList());
  }
}
