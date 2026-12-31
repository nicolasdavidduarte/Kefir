package com.kefir.services.ledger;

import com.kefir.entities.JournalEntry;
import com.kefir.persistence.repositories.JournalEntryRepository;
import com.kefir.web.dtos.ledger.JournalEntryResponse;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class JournalEntryQueryService {

  private final JournalEntryRepository journalEntryRepository;

  public JournalEntryQueryService(JournalEntryRepository journalEntryRepository) {
    this.journalEntryRepository = journalEntryRepository;
  }

  public List<JournalEntryResponse> getLedger(String entityType, Long id) {
    List<JournalEntry> entries =
        journalEntryRepository.findByEntityTypeAndEntityIdOrderByOperationDateDesc(entityType, id);
    return entries.stream().map(JournalEntryResponse::fromEntity).toList();
  }
}
