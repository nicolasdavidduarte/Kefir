package com.kefir.persistence.repositories;

import com.kefir.entities.JournalEntry;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long> {
  List<JournalEntry> findByEntityTypeAndEntityIdOrderByOperationDateDesc(
      String entityType, Long entityId);
}
