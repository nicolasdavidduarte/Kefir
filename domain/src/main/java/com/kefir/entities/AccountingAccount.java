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
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "accounting_account")
@NoArgsConstructor
public class AccountingAccount {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  @Column(name = "account_code", nullable = false)
  private String accountCode;

  @Column(name = "name", nullable = false)
  private String name;

  @Column(name = "account_type", nullable = false)
  private String accountType;

  @Column(name = "normal_balance", nullable = false)
  private String normalBalance;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "parent_account_id")
  private AccountingAccount parentAccount;

  @Column(name = "posting_allowed", nullable = false)
  private boolean postingAllowed;

  @Column(name = "active", nullable = false)
  private boolean active;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "created_by", nullable = false)
  private User createdBy;

  @Column(name = "created_at", nullable = false)
  private OffsetDateTime createdAt;

  @Override
  public String toString() {
    return "Id: "
        + id
        + " / Account Type: "
        + accountType
        + " / name: "
        + name
        + " / active: "
        + active;
  }

  public boolean canPost() {
    return active && postingAllowed;
  }

  public void activate() {
    active = true;
  }

  public void deactivate() {
    active = false;
  }

  public void enablePosting() {
    postingAllowed = true;
  }

  public void disablePosting() {
    postingAllowed = false;
  }
}
