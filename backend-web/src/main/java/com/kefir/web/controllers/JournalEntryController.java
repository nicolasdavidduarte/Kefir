package com.kefir.web.controllers;

import com.kefir.services.ledger.JournalEntryQueryService;
import com.kefir.web.dtos.ledger.JournalEntryResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/ledger")
public class JournalEntryController {
  private final JournalEntryQueryService journalEntryQueryService;

  public JournalEntryController(JournalEntryQueryService journalEntryQueryService) {
    this.journalEntryQueryService = journalEntryQueryService;
  }

  @GetMapping("/{entityType}/{id}")
  public List<JournalEntryResponse> getByEntityTypeAndId(
      @Valid @PathVariable String entityType, @PathVariable Long id) {
    return journalEntryQueryService.getLedger(entityType, id);
  }
}
