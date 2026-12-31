package com.kefir.web.controllers;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.kefir.services.ledger.JournalEntryQueryService;
import com.kefir.web.dtos.ledger.JournalEntryResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class JournalEntryControllerTest {

  @Mock private JournalEntryQueryService journalEntryQueryService;

  @InjectMocks private JournalEntryController journalEntryController;

  @Test
  void getByEntityTypeAndIdReturnsLedgerEntries() {
    String entityType = "LOAN";
    Long id = 42L;
    List<JournalEntryResponse> expected = List.of();
    when(journalEntryQueryService.getLedger(entityType, id)).thenReturn(expected);

    List<JournalEntryResponse> result = journalEntryController.getByEntityTypeAndId(entityType, id);

    assertSame(expected, result);
    verify(journalEntryQueryService).getLedger(entityType, id);
  }
}
