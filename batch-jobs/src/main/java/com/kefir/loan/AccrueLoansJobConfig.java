package com.kefir.loan;

import com.kefir.entities.Loan;
import com.kefir.entities.User;
import com.kefir.ledger.JournalEntryService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.scope.context.StepContext;
import org.springframework.batch.core.scope.context.StepSynchronizationManager;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.batch.infrastructure.item.database.JpaItemWriter;
import org.springframework.batch.infrastructure.item.database.JpaPagingItemReader;
import org.springframework.batch.infrastructure.item.database.builder.JpaItemWriterBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;

@Configuration
public class AccrueLoansJobConfig {
  private final Integer DAYS_365 = 365;
  private static final MathContext FINANCIAL_CONTEXT = new MathContext(16, RoundingMode.HALF_UP);

  private final DatabaseCheckListener databaseCheckListener;
  private final JournalEntryService journalEntryService;

  public AccrueLoansJobConfig(
      DatabaseCheckListener databaseCheckListener, JournalEntryService journalEntryService) {
    this.databaseCheckListener = databaseCheckListener;
    this.journalEntryService = journalEntryService;
  }

  @Bean
  public Job accrueLoansJob(JobRepository jobRepository, Step accrueLoansStep) {
    return new JobBuilder("accrueLoansJob", jobRepository)
        .start(accrueLoansStep)
        .listener(databaseCheckListener)
        .build();
  }

  @Bean
  public Step accrueLoansStep(
      JobRepository jobRepository,
      PlatformTransactionManager transactionManager,
      JpaPagingItemReader<Loan> reader,
      ItemProcessor<Loan, AccruedLoan> processor,
      ItemWriter<AccruedLoan> writer) {

    return new StepBuilder("accrueLoansStep", jobRepository)
        .<Loan, AccruedLoan>chunk(10)
        .transactionManager(transactionManager)
        .reader(reader)
        .processor(processor)
        .writer(writer)
        .build();
  }

  @Bean
  public ItemProcessor<Loan, AccruedLoan> loanAccrualProcessor(EntityManager em) {
    return loan -> {
      User user = getSystemUser(em);
      BigDecimal air =
          loan.getAnnualInterestRate().divide(BigDecimal.valueOf(100), FINANCIAL_CONTEXT);
      BigDecimal perDiem = air.divide(BigDecimal.valueOf(DAYS_365), FINANCIAL_CONTEXT);
      BigDecimal interestAmount =
          loan.getRemainingBalance().multiply(perDiem).setScale(4, RoundingMode.HALF_UP);
      loan.accrueInterest(user, interestAmount);
      return new AccruedLoan(loan, interestAmount, user);
    };
  }

  @Bean
  public ItemWriter<AccruedLoan> loanAccrualWriter(JpaItemWriter<Loan> loanWriter) {
    return chunk -> {
      Chunk<Loan> loans = new Chunk<>(chunk.getItems().stream().map(AccruedLoan::loan).toList());
      loanWriter.write(loans);
      for (AccruedLoan item : chunk.getItems()) {
        journalEntryService.recordInterestAccrual(item.loan(), item.interestAmount(), item.user());
      }
    };
  }

  @Bean
  @StepScope
  public JpaItemWriter<Loan> loanWriter(EntityManagerFactory emf) {
    return new JpaItemWriterBuilder<Loan>().entityManagerFactory(emf).build();
  }

  public record AccruedLoan(Loan loan, BigDecimal interestAmount, User user) {}

  private User getSystemUser(EntityManager em) {
    StepContext stepContext = StepSynchronizationManager.getContext();
    assert stepContext != null;
    Integer userId =
        (Integer)
            stepContext
                .getStepExecution()
                .getJobExecution()
                .getExecutionContext()
                .get("SYSTEM_USER");
    User user = em.find(User.class, userId);
    if (user == null) {
      throw new IllegalStateException("System user " + userId + " not found");
    }
    return user;
  }
}
