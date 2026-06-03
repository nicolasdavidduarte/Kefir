package com.kefir.exceptions;

import java.io.Serial;
import org.springframework.http.HttpStatus;

public class AccountNotFoundException extends ApiException {
  @Serial private static final long serialVersionUID = 1L;

  public AccountNotFoundException() {
    super(HttpStatus.NOT_FOUND, "Account not found");
  }
}
