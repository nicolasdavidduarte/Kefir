package com.kefir.persistence.repositories;

import com.kefir.entities.JournalEntry;
import com.kefir.enums.JournalEntryStatus;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface JournalEntryRepository extends JpaRepository<JournalEntry, Long> {

  @EntityGraph(
      attributePaths = {
        "lines",
        "reversalOfEntry",
        "reversedByEntry",
        "reversalOfEntry.reversedByEntry"
      })
  List<JournalEntry> findByEntityTypeAndEntityIdOrderByOperationDateDesc(
      String entityType, Long entityId);

  boolean existsByEntityTypeAndEntityIdAndEntryTypeAndStatus(
      String entityType, Long entityId, String entryType, JournalEntryStatus status);

  @Query(
      """
      SELECT COALESCE(SUM(jel.debitAmount - jel.creditAmount), 0)
      FROM JournalEntry je
      JOIN je.lines jel
      WHERE je.entityType = :entityType
        AND je.entityId = :entityId
        AND je.status IN :statuses
        AND jel.accountingAccountCode = :accountCode
      """)
  BigDecimal sumNetDebitBalanceByEntityAndAccountCode(
      @Param("entityType") String entityType,
      @Param("entityId") Long entityId,
      @Param("statuses") Collection<JournalEntryStatus> statuses,
      @Param("accountCode") String accountCode);
}
