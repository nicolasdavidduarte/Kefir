package com.kefir.persistence.repositories;

import com.kefir.entities.AccountingAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountingAccountRepository extends JpaRepository<AccountingAccount, Integer> {
  Optional<AccountingAccount> findByAccountCode(String code);
}
