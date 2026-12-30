package com.kefir.integration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.kefir.config.security.AuthenticatedUser;
import com.kefir.entities.*;
import com.kefir.entities.AccountType;
import com.kefir.entities.CustomerType;
import com.kefir.entities.DocumentType;
import com.kefir.entities.PersonType;
import com.kefir.enums.*;
import com.kefir.exceptions.ApiException;
import com.kefir.exceptions.ErrorCode;
import com.kefir.ledger.JournalEntryService;
import com.kefir.persistence.repositories.AccountRepository;
import com.kefir.persistence.repositories.AccountTypeRepository;
import com.kefir.persistence.repositories.AmortizationTypeRepository;
import com.kefir.persistence.repositories.BankBranchRepository;
import com.kefir.persistence.repositories.CurrencyRepository;
import com.kefir.persistence.repositories.CustomerRepository;
import com.kefir.persistence.repositories.CustomerTypeRepository;
import com.kefir.persistence.repositories.DocumentTypeRepository;
import com.kefir.persistence.repositories.JournalEntryRepository;
import com.kefir.persistence.repositories.LoanInstallmentRepository;
import com.kefir.persistence.repositories.LoanRepository;
import com.kefir.persistence.repositories.LoanTypeRepository;
import com.kefir.persistence.repositories.OperationLogRepository;
import com.kefir.persistence.repositories.PersonTypeRepository;
import com.kefir.persistence.repositories.UserRepository;
import com.kefir.services.account.AccountNumberGenerator;
import com.kefir.services.account.CBUGenerator;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

class LoanControllerIT extends IntegrationTestBase {
  @Autowired private MockMvc mockMvc;

  @Autowired private CustomerRepository customerRepository;

  @Autowired private PersonTypeRepository personTypeRepository;

  @Autowired private DocumentTypeRepository documentTypeRepository;

  @Autowired private CustomerTypeRepository customerTypeRepository;

  @Autowired private UserRepository userRepository;

  @Autowired private LoanTypeRepository loanTypeRepository;

  @Autowired private CurrencyRepository currencyRepository;

  @Autowired private AmortizationTypeRepository amortizationTypeRepository;

  @Autowired private LoanRepository loanRepository;

  @Autowired private LoanInstallmentRepository loanInstallmentRepository;

  @Autowired private AccountRepository accountRepository;

  @Autowired private AccountTypeRepository accountTypeRepository;

  @Autowired private BankBranchRepository bankBranchRepository;

  @Autowired private OperationLogRepository operationLogRepository;

  @Autowired private JournalEntryRepository journalEntryRepository;

  @Autowired private JournalEntryService journalEntryService;

  @Autowired private PlatformTransactionManager transactionManager;

  @BeforeEach
  void setup() {

    AuthenticatedUser principal = new AuthenticatedUser(1, "admin");

    UsernamePasswordAuthenticationToken authToken =
        new UsernamePasswordAuthenticationToken(
            principal, null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));

    SecurityContextHolder.getContext().setAuthentication(authToken);
  }

  @AfterEach
  void tearDown() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void createLoanSuccessfully() throws Exception {

    Customer customer = createTestCustomer(1, "123456789", CustomerStatus.ACTIVE);

    createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/create-loan-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    MvcResult result =
        mockMvc
            .perform(
                post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
            .andDo(print())
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.id").exists())
            .andReturn();

    String response = result.getResponse().getContentAsString();
    Long loanId = ((Number) JsonPath.read(response, "$.id")).longValue();

    Loan loan = loanRepository.findById(loanId).orElseThrow();
    assertThat(loan.getId()).isNotNull();

    List<LoanInstallment> loanInstallments =
        loanInstallmentRepository.findAllByLoanIdOrderByNumberAsc(loan.getId());
    assertThat(loanInstallments.size()).isEqualTo(4);

    OperationLog operationLog =
        operationLogRepository
            .findByEntityAndEntityIdAndOperation(
                EntityName.LOAN.name(), loan.getId(), LogOperation.CREATION.name())
            .orElseThrow();
    assertThat(operationLog.getComments())
        .isEqualTo(
            "Loan successfully created - CustomerId: 1 - Principal amount: 100.00 - Number of"
                + " installments: 4");
  }

  @Test
  void createLoanFailWhenAccountIsNotOpened() throws Exception {

    Customer customer = createTestCustomer(1, "123456789", CustomerStatus.ACTIVE);

    createTestAccount(customer, AccountStatus.PENDING, 100000001L, new BigDecimal("10000.00"));

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/create-loan-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    mockMvc
        .perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
        .andDo(print())
        .andExpect(status().isUnprocessableContent());
  }

  @Test
  void createLoanFailWhenAccountDoesNotBelongToCustomer() throws Exception {

    Customer customer1 = createTestCustomer(1, "123456789", CustomerStatus.ACTIVE);

    createTestCustomer(2, "123456790", CustomerStatus.ACTIVE);

    createTestAccount(customer1, AccountStatus.PENDING, 100000001L, new BigDecimal("10000.00"));

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/create-loan-fail-wrong-account.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    mockMvc
        .perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
        .andDo(print())
        .andExpect(status().isNotFound());
  }

  @Test
  void createLoanFailWhenPayloadIsInvalid() throws Exception {

    String invalidRequestBody = "{}";

    mockMvc
        .perform(
            post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(invalidRequestBody))
        .andDo(print())
        .andExpect(status().isBadRequest());
  }

  @Test
  void createLoanFailWhenPrincipalAmountIsNotPositive() throws Exception {
    Customer customer = createTestCustomer(1, "123456789", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    String requestBody =
        """
        {
          "customerId": %d,
          "accountId": %d,
          "loanType": "PERSONAL",
          "amortizationType":"AMERICAN",
          "principalAmount": -100.00,
          "currencyIsoCode": "USD",
          "numberOfInstallments": 4,
          "externalId": 2122
        }
        """
            .formatted(customer.getId(), account.getId());

    mockMvc
        .perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
        .andDo(print())
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message.principalAmount").exists());
  }

  @Test
  void createLoanFailWhenCurrencyDoesNotMatchAccount() throws Exception {
    Customer customer = createTestCustomer(1, "123456789", CustomerStatus.ACTIVE);
    Account account =
        createTestAccountWithCurrency(
            customer,
            AccountStatus.OPENED,
            100000001L,
            new BigDecimal("10000.00"),
            CurrencyIsoCodes.ARS.name());

    String requestBody =
        """
        {
          "customerId": %d,
          "accountId": %d,
          "loanType": "PERSONAL",
          "amortizationType":"AMERICAN",
          "principalAmount": 100.00,
          "currencyIsoCode": "USD",
          "numberOfInstallments": 4,
          "externalId": 2122
        }
        """
            .formatted(customer.getId(), account.getId());

    mockMvc
        .perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
        .andDo(print())
        .andExpect(status().isUnprocessableContent())
        .andExpect(
            jsonPath("$.message").value("Loan currency does not match with the account currency"));
  }

  @Test
  void createLoanFailWhenUserIsUnauthorized() throws Exception {
    AuthenticatedUser unauthorizedUser = new AuthenticatedUser(2, "viewer_user");
    UsernamePasswordAuthenticationToken lowPrivilegeToken =
        new UsernamePasswordAuthenticationToken(
            unauthorizedUser, null, List.of(new SimpleGrantedAuthority("ROLE_VIEWER")));

    SecurityContextHolder.getContext().setAuthentication(lowPrivilegeToken);

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/create-loan-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    mockMvc
        .perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
        .andDo(print())
        .andExpect(status().isForbidden());
  }

  @Test
  void createLoanFailWhenUserIsOperator() throws Exception {
    AuthenticatedUser operatorUser = new AuthenticatedUser(2, "operator_user");
    UsernamePasswordAuthenticationToken lowPrivilegeToken =
        new UsernamePasswordAuthenticationToken(
            operatorUser, null, List.of(new SimpleGrantedAuthority("ROLE_OPR")));

    SecurityContextHolder.getContext().setAuthentication(lowPrivilegeToken);

    Customer customer = createTestCustomer(1, "123456789", CustomerStatus.ACTIVE);
    createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/create-loan-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    mockMvc
        .perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
        .andDo(print())
        .andExpect(status().isCreated());
  }

  @Test
  void createLoanFailWhenDuplicated() throws Exception {

    Customer customer = createTestCustomer(1, "123456789", CustomerStatus.ACTIVE);
    createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/create-loan-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    mockMvc
        .perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
        .andDo(print())
        .andExpect(status().isCreated());

    mockMvc
        .perform(post("/api/loans").contentType(MediaType.APPLICATION_JSON).content(requestBody))
        .andDo(print())
        .andExpect(status().isConflict());
  }

  @Test
  void getAllLoansSuccessfully() throws Exception {
    Customer customer1 = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account1 =
        createTestAccount(customer1, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));
    createTestLoan(customer1, account1, 998L, LoanStatus.ACTIVE);

    Customer customer2 = createTestCustomer(2, "123456789", CustomerStatus.ACTIVE);
    Account account2 =
        createTestAccount(customer2, AccountStatus.OPENED, 100000002L, new BigDecimal("10000.00"));
    createTestLoan(customer2, account2, 999L, LoanStatus.ACTIVE);

    mockMvc
        .perform(get("/api/loans").contentType(MediaType.APPLICATION_JSON))
        .andDo(print())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(2))
        .andExpect(jsonPath("$.page").value(1))
        .andExpect(jsonPath("$.size").value(2))
        .andExpect(jsonPath("$.totalElements").value(2))
        .andExpect(jsonPath("$.totalPages").value(1))
        .andExpect(jsonPath("$.last").value(true))
        // First loan data
        .andExpect(jsonPath("$.content.[0].id").exists())
        .andExpect(jsonPath("$.content.[0].externalId").exists())
        .andExpect(jsonPath("$.content.[0].customer").value("John Doe"))
        .andExpect(jsonPath("$.content.[0].loanType").value("PERSONAL"))
        .andExpect(jsonPath("$.content.[0].amortizationType").value("FRENCH"))
        .andExpect(jsonPath("$.content.[0].currency").value("USD"))
        .andExpect(jsonPath("$.content.[0].numberOfInstallments").value(4))
        .andExpect(jsonPath("$.content.[0].annualInterestRate").value("75.0"))
        .andExpect(jsonPath("$.content.[0].monthlyInterestRate").value("6.25"))
        .andExpect(jsonPath("$.content.[0].totalPrincipal").value("10000.0"))
        .andExpect(jsonPath("$.content.[0].totalInterest").value("1609.81"))
        .andExpect(jsonPath("$.content.[0].openingDate").exists())
        .andExpect(jsonPath("$.content.[0].expirationDate").exists())
        .andExpect(jsonPath("$.content.[0].status").value("ACTIVE"))
        .andExpect(jsonPath("$.content.[0].createdBy").value("admin"))
        .andExpect(jsonPath("$.content.[0].createdAt").exists())
        .andExpect(jsonPath("$.content.[0].updatedBy").exists())
        .andExpect(jsonPath("$.content.[0].updatedAt").exists())

        // Second customer data
        .andExpect(jsonPath("$.content.[1].id").exists())
        .andExpect(jsonPath("$.content.[1].externalId").exists())
        .andExpect(jsonPath("$.content.[1].customer").value("John Doe"))
        .andExpect(jsonPath("$.content.[1].loanType").value("PERSONAL"))
        .andExpect(jsonPath("$.content.[1].amortizationType").value("FRENCH"))
        .andExpect(jsonPath("$.content.[1].currency").value("USD"))
        .andExpect(jsonPath("$.content.[1].numberOfInstallments").value(4))
        .andExpect(jsonPath("$.content.[1].annualInterestRate").value("75.0"))
        .andExpect(jsonPath("$.content.[1].monthlyInterestRate").value("6.25"))
        .andExpect(jsonPath("$.content.[1].totalPrincipal").value("10000.0"))
        .andExpect(jsonPath("$.content.[1].totalInterest").value("1609.81"))
        .andExpect(jsonPath("$.content.[1].openingDate").exists())
        .andExpect(jsonPath("$.content.[1].expirationDate").exists())
        .andExpect(jsonPath("$.content.[1].status").value("ACTIVE"))
        .andExpect(jsonPath("$.content.[1].createdBy").value("admin"))
        .andExpect(jsonPath("$.content.[1].createdAt").exists())
        .andExpect(jsonPath("$.content.[1].updatedBy").exists())
        .andExpect(jsonPath("$.content.[1].updatedAt").exists());
  }

  @Test
  void getAllLoansReturnsEmptyListWhenDatabaseIsEmpty() throws Exception {

    mockMvc.perform(get("/api/loans"));

    mockMvc
        .perform(get("/api/loans").contentType(MediaType.APPLICATION_JSON))
        .andDo(print())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.content.length()").value(0));
  }

  @Test
  void getLoanByIdSuccessfully() throws Exception {
    Customer customer1 = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer1, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));
    Loan loan = createTestLoan(customer1, account, 999L, LoanStatus.ACTIVE);

    mockMvc
        .perform(get("/api/loans/" + loan.getId()).contentType(MediaType.APPLICATION_JSON))
        .andDo(print())
        .andExpect(status().isOk())
        .andExpect(jsonPath("id").exists())
        .andExpect(jsonPath("externalId").exists())
        .andExpect(jsonPath("customer").value("John Doe"))
        .andExpect(jsonPath("loanType").value("PERSONAL"))
        .andExpect(jsonPath("amortizationType").value("FRENCH"))
        .andExpect(jsonPath("currency").value("USD"))
        .andExpect(jsonPath("numberOfInstallments").value(4))
        .andExpect(jsonPath("annualInterestRate").value("75.0"))
        .andExpect(jsonPath("monthlyInterestRate").value("6.25"))
        .andExpect(jsonPath("totalPrincipal").value("10000.0"))
        .andExpect(jsonPath("totalInterest").value("1609.81"))
        .andExpect(jsonPath("openingDate").exists())
        .andExpect(jsonPath("expirationDate").exists())
        .andExpect(jsonPath("status").value("ACTIVE"))
        .andExpect(jsonPath("createdBy").value("admin"))
        .andExpect(jsonPath("createdAt").exists())
        .andExpect(jsonPath("updatedBy").exists())
        .andExpect(jsonPath("updatedAt").exists());
  }

  @Test
  void getLoanByIdFailWhenNotFound() throws Exception {
    mockMvc
        .perform(get("/api/loans/99").contentType(MediaType.APPLICATION_JSON))
        .andDo(print())
        .andExpect(status().isNotFound());
  }

  @Test
  void getAllLoansWithPagination() throws Exception {
    Customer customer1 = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account1 =
        createTestAccount(customer1, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    createTestLoan(customer1, account1, 996L, LoanStatus.ACTIVE);
    createTestLoan(customer1, account1, 997L, LoanStatus.ACTIVE);
    createTestLoan(customer1, account1, 998L, LoanStatus.ACTIVE);
    createTestLoan(customer1, account1, 999L, LoanStatus.ACTIVE);

    mockMvc
        .perform(get("/api/loans?page=2&size=2").contentType(MediaType.APPLICATION_JSON))
        .andDo(print())
        .andExpect(jsonPath("$.content.length()").value(2))
        .andExpect(jsonPath("$.page").value(2))
        .andExpect(jsonPath("$.size").value(2))
        .andExpect(jsonPath("$.totalElements").value(4))
        .andExpect(jsonPath("$.totalPages").value(2))
        .andExpect(jsonPath("$.last").value(true))
        // First loan / id = 3
        .andExpect(jsonPath("$.content.[0].id").value("3"))
        // Second loan data / id = 4
        .andExpect(jsonPath("$.content.[1].id").value("4"));
  }

  @ParameterizedTest
  @CsvSource({
    "'page=0&size=2', 'Page must be greater than 0'",
    "'page=1&size=-3', 'Size must be greater than 0'",
    "'page=1&size=23', 'Size must not exceed 20'",
    "'page=2', 'Page and size must be provided together'",
    "'size=23', 'Page and size must be provided together'"
  })
  void getAllLoansWithInvalidPaginationParametersReturnsBadRequest(
      String queryParams, String expectedMessage) throws Exception {

    mockMvc
        .perform(get("/api/loans?" + queryParams))
        .andExpect(status().isBadRequest())
        .andExpect(jsonPath("$.message").value(expectedMessage));
  }

  @Test
  void approveLoanSuccessfully() throws Exception {

    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    Loan loan = createTestLoan(customer, account, 996L, LoanStatus.PENDING);

    mockMvc
        .perform(
            patch("/api/loans/" + loan.getId() + "/approve")
                .contentType(MediaType.APPLICATION_JSON))
        .andDo(print())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("ACTIVE"));

    OperationLog operationLog =
        operationLogRepository
            .findByEntityAndEntityIdAndOperation(
                EntityName.LOAN.name(), loan.getId(), LogOperation.APPROVAL.name())
            .orElseThrow();
    assertThat(operationLog.getComments()).isEqualTo("Loan successfully approved");

    List<JournalEntry> journalEntries =
        journalEntryRepository.findByEntityTypeAndEntityIdOrderByOperationDateDesc(
            EntityName.LOAN.name(), loan.getId());
    assertThat(journalEntries).hasSize(1);
    assertThat(journalEntries.getFirst().getEntryType())
        .isEqualTo(JournalEntryType.DISBURSEMENT.name());
    assertThat(journalEntries.getFirst().getStatus()).isEqualTo(JournalEntryStatus.POSTED);
    assertPostedBalancedJournalEntry(
        loan.getId(),
        JournalEntryType.DISBURSEMENT,
        Map.of("1100", new BigDecimal("10000.0000")),
        Map.of("2100", new BigDecimal("10000.0000")));
  }

  @ParameterizedTest
  @EnumSource(
      value = LoanStatus.class,
      names = {"PENDING"},
      mode = EnumSource.Mode.EXCLUDE)
  void approveLoanFailWhenStateIsNotPending(LoanStatus status) throws Exception {

    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    Loan loan = createTestLoan(customer, account, 996L, status);

    mockMvc
        .perform(
            patch("/api/loans/" + loan.getId() + "/approve")
                .contentType(MediaType.APPLICATION_JSON))
        .andDo(print())
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.message").value("Loan is not in a valid state"));
  }

  @Test
  void chargeOffLoanSuccessfully() throws Exception {

    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    Loan loan = createTestLoan(customer, account, 996L, LoanStatus.ACTIVE);

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/charge-off-loan-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    mockMvc
        .perform(
            post("/api/loans/" + loan.getId() + "/chargeoff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
        .andDo(print())
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CHARGE_OFF"));

    OperationLog operationLog =
        operationLogRepository
            .findByEntityAndEntityIdAndOperation(
                EntityName.LOAN.name(), loan.getId(), LogOperation.CHARGE_OFF.name())
            .orElseThrow();
    assertThat(operationLog.getComments())
        .isEqualTo(
            "Exhausted all internal and external collection efforts; balance deemed"
                + " uncollectible.");

    List<JournalEntry> journalEntries =
        journalEntryRepository.findByEntityTypeAndEntityIdOrderByOperationDateDesc(
            EntityName.LOAN.name(), loan.getId());
    assertThat(journalEntries)
        .filteredOn(entry -> JournalEntryType.CHARGE_OFF.name().equals(entry.getEntryType()))
        .hasSize(1)
        .allSatisfy(entry -> assertThat(entry.getStatus()).isEqualTo(JournalEntryStatus.POSTED));
    assertPostedBalancedJournalEntry(
        loan.getId(),
        JournalEntryType.CHARGE_OFF,
        Map.of("5100", new BigDecimal("10000.0000")),
        Map.of("1100", new BigDecimal("10000.0000")));
  }

  @Test
  void chargeOffLoanClearsOutstandingAccruedInterestReceivable() throws Exception {
    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("20000.00"));
    Loan loan = createTestLoan(customer, account, 996L, LoanStatus.ACTIVE);
    User user = userRepository.findById(1).orElseThrow();

    LoanInstallment firstInstallment =
        loanInstallmentRepository.findByLoanIdAndNumber(loan.getId(), 1).orElseThrow();
    BigDecimal accruedAmount = firstInstallment.getInterestAmount().add(new BigDecimal("25.0000"));
    journalEntryService.recordInterestAccrual(loan, accruedAmount, user);

    String paymentBody =
        new ClassPathResource("requests/loan/loan-payment-success.json")
            .getContentAsString(StandardCharsets.UTF_8);
    mockMvc
        .perform(
            post("/api/loans/" + loan.getId() + "/installments/1/payment")
                .contentType(MediaType.APPLICATION_JSON)
                .content(paymentBody))
        .andExpect(status().isOk());

    String chargeOffBody =
        new ClassPathResource("requests/loan/charge-off-loan-success.json")
            .getContentAsString(StandardCharsets.UTF_8);
    mockMvc
        .perform(
            post("/api/loans/" + loan.getId() + "/chargeoff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(chargeOffBody))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.status").value("CHARGE_OFF"));

    BigDecimal net1110Balance =
        journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
            EntityName.LOAN.name(),
            loan.getId(),
            List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
            "1110");
    assertThat(net1110Balance).isEqualByComparingTo(BigDecimal.ZERO);
    assertPostedBalancedJournalEntry(
        loan.getId(),
        JournalEntryType.CHARGE_OFF,
        Map.of("5100", new BigDecimal("7747.5500")),
        Map.of(
            "1100", new BigDecimal("7722.5500"),
            "1110", new BigDecimal("25.0000")));
  }

  @Test
  void payoffPreservesExcessAccruedInterestUntilFinalInstallment() throws Exception {
    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("20000.00"));
    Loan loan = createTestLoan(customer, account, 996L, LoanStatus.ACTIVE);
    User user = userRepository.findById(1).orElseThrow();
    BigDecimal excessAccrual = new BigDecimal("1000.0000");
    BigDecimal firstInstallmentInterest =
        loanInstallmentRepository
            .findByLoanIdAndNumber(loan.getId(), 1)
            .orElseThrow()
            .getInterestAmount();
    journalEntryService.recordInterestAccrual(
        loan, firstInstallmentInterest.add(excessAccrual), user);

    String paymentBody =
        new ClassPathResource("requests/loan/loan-payment-success.json")
            .getContentAsString(StandardCharsets.UTF_8);
    List<BigDecimal> expectedAccruedInterestBalances =
        List.of(
            new BigDecimal("1000.0000"),
            new BigDecimal("517.3400"),
            new BigDecimal("185.9200"),
            BigDecimal.ZERO);

    for (int installmentNumber = 1; installmentNumber <= 4; installmentNumber++) {
      mockMvc
          .perform(
              post("/api/loans/" + loan.getId() + "/installments/" + installmentNumber + "/payment")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(paymentBody))
          .andExpect(status().isOk());

      BigDecimal netAccruedInterest =
          journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
              EntityName.LOAN.name(),
              loan.getId(),
              List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
              "1110");
      assertThat(netAccruedInterest)
          .isEqualByComparingTo(expectedAccruedInterestBalances.get(installmentNumber - 1));
    }
  }

  @Test
  void finalPrincipalSettlementSeedsHistoricalLoanWithoutWritingOffPrincipal() {
    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("20000.00"));
    Loan loan = createTestLoan(customer, account, 996L, LoanStatus.ACTIVE);
    JournalEntry disbursement =
        journalEntryRepository
            .findByEntityTypeAndEntityIdOrderByOperationDateDesc(
                EntityName.LOAN.name(), loan.getId())
            .stream()
            .filter(entry -> JournalEntryType.DISBURSEMENT.name().equals(entry.getEntryType()))
            .findFirst()
            .orElseThrow();

    TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
    transactionTemplate.executeWithoutResult(
        ignored -> {
          JournalEntry managedDisbursement =
              journalEntryRepository.findById(disbursement.getId()).orElseThrow();
          User user = userRepository.findById(1).orElseThrow();
          journalEntryRepository.save(
              managedDisbursement.reverse(user, "Reverse historical opening"));
        });
    transactionTemplate.executeWithoutResult(
        ignored -> {
          Loan managedLoan = loanRepository.findById(loan.getId()).orElseThrow();
          User user = userRepository.findById(1).orElseThrow();
          journalEntryService.reconcileFinalPrincipalSettlement(managedLoan, user);
        });

    List<JournalEntry> journalEntries =
        journalEntryRepository.findByEntityTypeAndEntityIdOrderByOperationDateDesc(
            EntityName.LOAN.name(), loan.getId());
    assertThat(journalEntries)
        .filteredOn(entry -> JournalEntryType.DISBURSEMENT.name().equals(entry.getEntryType()))
        .hasSize(2)
        .filteredOn(entry -> entry.getStatus() == JournalEntryStatus.POSTED)
        .hasSize(1);
    assertThat(journalEntries)
        .filteredOn(entry -> JournalEntryType.PAYMENT.name().equals(entry.getEntryType()))
        .isEmpty();
    assertThat(
            journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
                EntityName.LOAN.name(),
                loan.getId(),
                List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
                "1100"))
        .isEqualByComparingTo(new BigDecimal("10000.00"));
    assertThat(
            journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
                EntityName.LOAN.name(),
                loan.getId(),
                List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
                "4100"))
        .isEqualByComparingTo(BigDecimal.ZERO);
  }

  @ParameterizedTest
  @EnumSource(
      value = LoanStatus.class,
      names = {"ACTIVE"},
      mode = EnumSource.Mode.EXCLUDE)
  void chargeOffLoanFailWhenStatusIsNotActive(LoanStatus status) throws Exception {

    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    Loan loan = createTestLoan(customer, account, 996L, status);

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/charge-off-loan-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    mockMvc
        .perform(
            post("/api/loans/" + loan.getId() + "/chargeoff")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
        .andDo(print())
        .andExpect(status().isUnprocessableContent())
        .andExpect(jsonPath("$.message").value("Loan is not in a valid state"));
  }

  @Test
  void createPaymentSuccessfully() throws Exception {
    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    Loan loan = createTestLoan(customer, account, 996L, LoanStatus.ACTIVE);

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/loan-payment-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    int installment = 1;

    mockMvc
        .perform(
            post("/api/loans/" + loan.getId() + "/installments/" + installment + "/payment")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
        .andDo(print())
        .andExpect(status().isOk());

    Loan updatedLoan = loanRepository.findById(loan.getId()).orElseThrow();
    LoanInstallment loanInstallment =
        loanInstallmentRepository.findByLoanIdAndNumber(loan.getId(), installment).orElseThrow();

    BigDecimal loanRemainingBalance =
        loan.getPrincipalAmount().subtract(loanInstallment.getPrincipalAmount());
    assertThat(updatedLoan.getRemainingBalance()).isEqualTo(loanRemainingBalance);
    assertThat(loanInstallment.getStatus()).isEqualTo(LoanInstallmentStatus.PAID);

    List<JournalEntry> journalEntries =
        journalEntryRepository.findByEntityTypeAndEntityIdOrderByOperationDateDesc(
            EntityName.LOAN.name(), loan.getId());
    assertThat(journalEntries)
        .filteredOn(entry -> JournalEntryType.PAYMENT.name().equals(entry.getEntryType()))
        .hasSize(1)
        .allSatisfy(entry -> assertThat(entry.getStatus()).isEqualTo(JournalEntryStatus.POSTED));
    assertPostedBalancedJournalEntry(
        loan.getId(),
        JournalEntryType.PAYMENT,
        Map.of("2100", new BigDecimal("2902.4500")),
        Map.of(
            "1100", new BigDecimal("2277.4500"),
            "1110", new BigDecimal("625.0000")));
    assertThat(
            journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
                EntityName.LOAN.name(),
                loan.getId(),
                List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
                "1110"))
        .isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(
            journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
                EntityName.LOAN.name(),
                loan.getId(),
                List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
                "1100"))
        .isEqualByComparingTo(new BigDecimal("7722.5500"));
  }

  @Test
  void paymentFailWhenAccountHasNoFunds() throws Exception {
    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("10000.00"));

    Loan loan = createTestLoan(customer, account, 996L, LoanStatus.ACTIVE);

    account.setBalance(new BigDecimal("1000.00"));
    accountRepository.save(account);

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/loan-payment-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    int installment = 1;

    mockMvc
        .perform(
            post("/api/loans/" + loan.getId() + "/installments/" + installment + "/payment")
                .contentType(MediaType.APPLICATION_JSON)
                .content(requestBody))
        .andDo(print())
        .andExpect(status().isUnprocessableContent())
        .andExpect(
            jsonPath("message")
                .value("Account does not have the necessary funds to complete the operation"));

    List<JournalEntry> journalEntries =
        journalEntryRepository.findByEntityTypeAndEntityIdOrderByOperationDateDesc(
            EntityName.LOAN.name(), loan.getId());
    assertThat(journalEntries)
        .filteredOn(entry -> JournalEntryType.PAYMENT.name().equals(entry.getEntryType()))
        .isEmpty();
  }

  @Test
  void payOffSuccessfully() throws Exception {
    Customer customer = createTestCustomer(1, "123456788", CustomerStatus.ACTIVE);
    Account account =
        createTestAccount(customer, AccountStatus.OPENED, 100000001L, new BigDecimal("20000.00"));

    Loan loan = createTestLoan(customer, account, 996L, LoanStatus.ACTIVE);

    String requestBody;
    try {
      requestBody =
          new ClassPathResource("requests/loan/loan-payment-success.json")
              .getContentAsString(StandardCharsets.UTF_8);
    } catch (IOException e) {
      throw new IllegalStateException("File not found or unreadable", e);
    }

    for (int i = 1; i <= 4; i++) {
      mockMvc
          .perform(
              post("/api/loans/" + loan.getId() + "/installments/" + i + "/payment")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(requestBody))
          .andDo(print())
          .andExpect(status().isOk());
    }

    List<LoanInstallment> loanInstallments =
        loanInstallmentRepository.findAllByLoanIdOrderByNumberAsc(loan.getId());
    for (LoanInstallment li : loanInstallments) {
      assertThat(li.getStatus()).isEqualTo(LoanInstallmentStatus.PAID);
    }

    Loan loanPayOff = loanRepository.findById(loan.getId()).orElseThrow();
    assertThat(loanPayOff.getStatus()).isEqualTo(LoanStatus.CLOSED);
    assertThat(loanPayOff.getRemainingBalance()).isEqualByComparingTo(BigDecimal.ZERO);

    List<JournalEntry> journalEntries =
        journalEntryRepository.findByEntityTypeAndEntityIdOrderByOperationDateDesc(
            EntityName.LOAN.name(), loan.getId());
    assertThat(journalEntries)
        .filteredOn(entry -> JournalEntryType.PAYMENT.name().equals(entry.getEntryType()))
        .hasSize(4)
        .allSatisfy(entry -> assertThat(entry.getStatus()).isEqualTo(JournalEntryStatus.POSTED));
    assertThat(
            journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
                EntityName.LOAN.name(),
                loan.getId(),
                List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
                "1110"))
        .isEqualByComparingTo(BigDecimal.ZERO);
    assertThat(
            journalEntryRepository.sumNetDebitBalanceByEntityAndAccountCode(
                EntityName.LOAN.name(),
                loan.getId(),
                List.of(JournalEntryStatus.POSTED, JournalEntryStatus.REVERSED),
                "1100"))
        .isEqualByComparingTo(BigDecimal.ZERO);
  }

  private void assertPostedBalancedJournalEntry(
      Long loanId,
      JournalEntryType entryType,
      Map<String, BigDecimal> expectedDebits,
      Map<String, BigDecimal> expectedCredits) {
    TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
    transactionTemplate.executeWithoutResult(
        ignored -> {
          List<JournalEntry> entries =
              journalEntryRepository
                  .findByEntityTypeAndEntityIdOrderByOperationDateDesc(
                      EntityName.LOAN.name(), loanId)
                  .stream()
                  .filter(entry -> entryType.name().equals(entry.getEntryType()))
                  .toList();
          assertThat(entries).hasSize(1);

          JournalEntry entry = entries.getFirst();
          assertThat(entry.getStatus()).isEqualTo(JournalEntryStatus.POSTED);
          List<JournalEntryLine> lines = entry.getLines();
          assertThat(lines).hasSize(expectedDebits.size() + expectedCredits.size());

          BigDecimal totalDebits =
              lines.stream()
                  .map(JournalEntryLine::getDebitAmount)
                  .reduce(BigDecimal.ZERO, BigDecimal::add);
          BigDecimal totalCredits =
              lines.stream()
                  .map(JournalEntryLine::getCreditAmount)
                  .reduce(BigDecimal.ZERO, BigDecimal::add);
          assertThat(totalDebits).isEqualByComparingTo(totalCredits);

          expectedDebits.forEach(
              (accountCode, amount) ->
                  assertJournalEntryLine(lines, accountCode, amount, BigDecimal.ZERO));
          expectedCredits.forEach(
              (accountCode, amount) ->
                  assertJournalEntryLine(lines, accountCode, BigDecimal.ZERO, amount));
        });
  }

  private void assertJournalEntryLine(
      List<JournalEntryLine> lines,
      String accountCode,
      BigDecimal expectedDebit,
      BigDecimal expectedCredit) {
    List<JournalEntryLine> matchingLines =
        lines.stream().filter(line -> accountCode.equals(line.getAccountingAccountCode())).toList();
    assertThat(matchingLines).hasSize(1);
    assertThat(matchingLines.getFirst().getDebitAmount()).isEqualByComparingTo(expectedDebit);
    assertThat(matchingLines.getFirst().getCreditAmount()).isEqualByComparingTo(expectedCredit);
  }

  private Customer createTestCustomer(Integer id, String documentNumber, CustomerStatus status) {
    PersonType personType =
        personTypeRepository
            .findById(1)
            .orElseThrow(() -> new ApiException(ErrorCode.PERSON_TYPE_NOT_FOUND));
    DocumentType documentType =
        documentTypeRepository
            .findById(id)
            .orElseThrow(() -> new ApiException(ErrorCode.DOCUMENT_TYPE_NOT_FOUND));
    CustomerType customerType =
        customerTypeRepository
            .findById(1)
            .orElseThrow(() -> new ApiException(ErrorCode.CUSTOMER_TYPE_NOT_FOUND));
    User user =
        userRepository.findById(2).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));

    OffsetDateTime now = OffsetDateTime.now();

    return customerRepository.save(
        Customer.builder()
            .name1("John")
            .lastname1("Doe")
            .fullname("John Doe")
            .personType(personType)
            .documentType(documentType)
            .documentNumber(documentNumber)
            .customerType(customerType)
            .createdBy(user)
            .createdAt(now)
            .updatedBy(user)
            .updatedAt(now)
            .status(status)
            .build());
  }

  private Account createTestAccount(
      Customer customer, AccountStatus status, long sequence, BigDecimal initialBalance) {

    String name = com.kefir.enums.AccountType.SAVINGS_ACCOUNT.getDbName();
    AccountType accountType =
        accountTypeRepository
            .findByNameIgnoreCase(name)
            .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_TYPE_NOT_FOUND));

    Currency currency =
        currencyRepository
            .findByIsoCode(CurrencyIsoCodes.USD.name())
            .orElseThrow(() -> new ApiException(ErrorCode.CURRENCY_NOT_FOUND));

    BankBranch bankBranch =
        bankBranchRepository
            .findById(1)
            .orElseThrow(() -> new ApiException(ErrorCode.BANK_BRANCH_NOT_FOUND));

    User user =
        userRepository.findById(2).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));

    String accountNumber =
        AccountNumberGenerator.INSTANCE.generate(accountType.getCode(), sequence);

    String cbu =
        CBUGenerator.INSTANCE.generate(
            bankBranch.getBank().getId(), bankBranch.getBranchNumber(), accountNumber);

    Account account =
        new Account(
            0L,
            accountType,
            customer,
            currency,
            bankBranch.getBank(),
            accountNumber,
            cbu,
            initialBalance,
            status,
            user,
            OffsetDateTime.now(),
            user,
            OffsetDateTime.now());

    return accountRepository.save(account);
  }

  private Account createTestAccountWithCurrency(
      Customer customer,
      AccountStatus status,
      long sequence,
      BigDecimal initialBalance,
      String currencyIsoCode) {

    String name = com.kefir.enums.AccountType.SAVINGS_ACCOUNT.getDbName();
    AccountType accountType =
        accountTypeRepository
            .findByNameIgnoreCase(name)
            .orElseThrow(() -> new ApiException(ErrorCode.ACCOUNT_TYPE_NOT_FOUND));

    Currency currency =
        currencyRepository
            .findByIsoCode(currencyIsoCode)
            .orElseThrow(() -> new ApiException(ErrorCode.CURRENCY_NOT_FOUND));

    BankBranch bankBranch =
        bankBranchRepository
            .findById(1)
            .orElseThrow(() -> new ApiException(ErrorCode.BANK_BRANCH_NOT_FOUND));

    User user =
        userRepository.findById(2).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));

    String accountNumber =
        AccountNumberGenerator.INSTANCE.generate(accountType.getCode(), sequence);

    String cbu =
        CBUGenerator.INSTANCE.generate(
            bankBranch.getBank().getId(), bankBranch.getBranchNumber(), accountNumber);

    Account account =
        new Account(
            0L,
            accountType,
            customer,
            currency,
            bankBranch.getBank(),
            accountNumber,
            cbu,
            initialBalance,
            status,
            user,
            OffsetDateTime.now(),
            user,
            OffsetDateTime.now());

    return accountRepository.save(account);
  }

  private Loan createTestLoan(
      Customer customer, Account account, Long externalId, LoanStatus status) {

    LoanType loanType =
        loanTypeRepository
            .findByNameIgnoringCase(LoanTypeName.PERSONAL.name())
            .orElseThrow(() -> new ApiException(ErrorCode.LOAN_TYPE_NOT_FOUND));

    Currency currency =
        currencyRepository
            .findByIsoCode(CurrencyIsoCodes.USD.name())
            .orElseThrow(() -> new ApiException(ErrorCode.CURRENCY_NOT_FOUND));

    AmortizationType amortizationType =
        amortizationTypeRepository
            .findByName(AmortizationTypeName.FRENCH)
            .orElseThrow(() -> new ApiException(ErrorCode.AMORTIZATION_TYPE_NOT_FOUND));

    OffsetDateTime now = OffsetDateTime.now();

    User user =
        userRepository.findById(2).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));

    Loan loan =
        loanRepository.save(
            Loan.builder()
                .customer(customer)
                .account(account)
                .loanType(loanType)
                .numberOfInstallments(4)
                .currency(currency)
                .amortizationType(amortizationType)
                .annualInterestRate(new BigDecimal("75.00"))
                .monthlyInterestRate(new BigDecimal("6.25"))
                .principalAmount(new BigDecimal("10000.00"))
                .interestAmount(new BigDecimal("1609.81"))
                .totalOperationAmount(new BigDecimal("11609.80"))
                .openingDate(now)
                .expirationDate(now.plusMonths(4))
                .remainingBalance(new BigDecimal("10000.00"))
                .externalId(externalId)
                .status(status)
                .createdBy(user)
                .createdAt(now)
                .updatedBy(user)
                .updatedAt(now)
                .build());

    LoanInstallment inst1 =
        LoanInstallment.createNew(
            loan,
            1,
            new BigDecimal("2277.4500"),
            new BigDecimal("625.0000"),
            new BigDecimal("2902.4500"),
            new BigDecimal("7722.5500"),
            now.plusMonths(1),
            user);
    LoanInstallment inst2 =
        LoanInstallment.createNew(
            loan,
            2,
            new BigDecimal("2419.7900"),
            new BigDecimal("482.6600"),
            new BigDecimal("2902.4500"),
            new BigDecimal("5302.7600"),
            now.plusMonths(2),
            user);
    LoanInstallment inst3 =
        LoanInstallment.createNew(
            loan,
            3,
            new BigDecimal("2571.0300"),
            new BigDecimal("331.4200"),
            new BigDecimal("2902.4500"),
            new BigDecimal("2731.7300"),
            now.plusMonths(3),
            user);
    LoanInstallment inst4 =
        LoanInstallment.createNew(
            loan,
            4,
            new BigDecimal("2731.7300"),
            new BigDecimal("170.7300"),
            new BigDecimal("2902.4500"),
            new BigDecimal("0.0000"),
            now.plusMonths(4),
            user);

    loanInstallmentRepository.saveAll(List.of(inst1, inst2, inst3, inst4));

    if (status == LoanStatus.ACTIVE) {
      User disbursementUser =
          userRepository.findById(1).orElseThrow(() -> new ApiException(ErrorCode.USER_NOT_FOUND));
      TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);
      transactionTemplate.executeWithoutResult(
          ignored -> {
            Loan managedLoan =
                loanRepository
                    .findById(loan.getId())
                    .orElseThrow(() -> new ApiException(ErrorCode.LOAN_NOT_FOUND));
            journalEntryService.recordDisbursement(managedLoan, disbursementUser);
          });
    }

    return loan;
  }
}
