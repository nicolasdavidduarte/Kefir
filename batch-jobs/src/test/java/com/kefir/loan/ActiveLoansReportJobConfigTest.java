package com.kefir.loan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import jakarta.persistence.EntityManagerFactory;
import java.io.File;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.scope.StepScope;
import org.springframework.batch.core.scope.context.StepSynchronizationManager;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.batch.infrastructure.item.file.FlatFileItemWriter;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.test.util.AopTestUtils;
import org.springframework.transaction.PlatformTransactionManager;

class ActiveLoansReportJobConfigTest {

  @Test
  @DisplayName("parseReportDate parses ISO format yyyy-MM-dd correctly")
  void shouldParseIsoDate() {
    LocalDate date = ActiveLoansReportJobConfig.parseReportDate("2026-11-27");
    assertThat(date).isEqualTo(LocalDate.of(2026, 11, 27));
  }

  @Test
  @DisplayName("parseReportDate parses compact format yyyyMMdd correctly")
  void shouldParseCompactDate() {
    LocalDate date = ActiveLoansReportJobConfig.parseReportDate("20261127");
    assertThat(date).isEqualTo(LocalDate.of(2026, 11, 27));
  }

  @Test
  @DisplayName("parseReportDate falls back to today on null or invalid input")
  void shouldFallbackToTodayOnInvalidInput() {
    LocalDate today = LocalDate.now();
    assertThat(ActiveLoansReportJobConfig.parseReportDate(null)).isEqualTo(today);
    assertThat(ActiveLoansReportJobConfig.parseReportDate("")).isEqualTo(today);
    assertThat(ActiveLoansReportJobConfig.parseReportDate("invalid-date")).isEqualTo(today);
    assertThat(ActiveLoansReportJobConfig.parseReportDate("20260229")).isEqualTo(today);
  }

  @Test
  @DisplayName("resolveOutputFile handles explicit csv file path")
  void shouldResolveExplicitCsvPath() {
    File file =
        ActiveLoansReportJobConfig.resolveOutputFile(
            "/tmp/custom_output.csv", "DEFAULT.csv", "./reports");
    assertThat(file.getPath()).isEqualTo("/tmp/custom_output.csv");
  }

  @Test
  @DisplayName("resolveOutputFile handles directory path")
  void shouldResolveDirectoryPath() {
    File file =
        ActiveLoansReportJobConfig.resolveOutputFile(
            "/tmp/output_dir", "REPORT_20261127.csv", "./reports");
    assertThat(file.getPath())
        .isEqualTo(new File("/tmp/output_dir", "REPORT_20261127.csv").getPath());
  }

  @Test
  @DisplayName("resolveOutputFile treats dotted path with trailing separator as directory")
  void shouldResolveDottedDirectoryPathWithTrailingSeparator() {
    File file =
        ActiveLoansReportJobConfig.resolveOutputFile(
            "/tmp/reports.v1/", "REPORT_20261127.csv", "./reports");
    assertThat(file.getPath())
        .isEqualTo(new File("/tmp/reports.v1/", "REPORT_20261127.csv").getPath());
  }

  @Test
  @DisplayName("resolveOutputFile falls back to default directory")
  void shouldFallbackToDefaultDirectory() {
    File file =
        ActiveLoansReportJobConfig.resolveOutputFile(null, "REPORT_20261127.csv", "./reports");
    assertThat(file.getPath()).isEqualTo(new File("./reports", "REPORT_20261127.csv").getPath());
  }

  @Test
  @DisplayName(
      "DailyReportJobParametersIncrementer populates default reportDate, statusFilter, and run.id")
  void shouldIncrementParametersWithDefaults() {
    ActiveLoansReportJobConfig.DailyReportJobParametersIncrementer incrementer =
        new ActiveLoansReportJobConfig.DailyReportJobParametersIncrementer();

    JobParameters params = incrementer.getNext(new JobParameters());
    assertThat(params.getString("reportDate")).isNotNull();
    assertThat(params.getString("statusFilter")).isEqualTo("ACTIVE");
    assertThat(params.getLong("run.id")).isNotNull();

    // When parameters already provided, existing values are preserved
    JobParameters existing =
        new JobParametersBuilder()
            .addString("reportDate", "2026-10-15")
            .addString("statusFilter", "CLOSED")
            .toJobParameters();

    JobParameters next = incrementer.getNext(existing);
    assertThat(next.getString("reportDate")).isEqualTo("2026-10-15");
    assertThat(next.getString("statusFilter")).isEqualTo("CLOSED");
    assertThat(next.getLong("run.id")).isNotNull();
  }

  @Test
  @DisplayName(
      "Step-scoped processor and writer share the same resolvedReportDate per step when reportDate"
          + " is absent or blank")
  void shouldShareResolvedReportDateBetweenProcessorAndWriterPerStep(@TempDir Path tempDir) {
    try (AnnotationConfigApplicationContext context = createStepScopeContext()) {
      JobParameters blankDateParams =
          new JobParametersBuilder()
              .addString("reportDate", "   ")
              .addString("outputPath", tempDir.toString())
              .toJobParameters();

      JobExecution jobExecution1 =
          new JobExecution(1L, new JobInstance(1L, "loanReportJob"), blankDateParams);
      StepExecution step1 = new StepExecution(1L, "loanReportStep", jobExecution1);

      ActiveLoansReportJobConfig.ReportDateHolder firstStepHolder;
      StepSynchronizationManager.register(step1);
      try {
        ActiveLoansReportJobConfig.ReportDateHolder holderProxy =
            context.getBean(ActiveLoansReportJobConfig.ReportDateHolder.class);
        ItemProcessor<com.kefir.entities.Loan, LoanReportLine> processorProxy =
            context.getBean("loanProcessor", ItemProcessor.class);
        FlatFileItemWriter<LoanReportLine> writerProxy =
            context.getBean("loanFileWriter", FlatFileItemWriter.class);

        firstStepHolder = AopTestUtils.getTargetObject(holderProxy);
        LoanReportProcessor processorTarget = AopTestUtils.getTargetObject(processorProxy);
        LocalDate resolved = firstStepHolder.getReportDate();

        assertThat(processorTarget.getReportDate()).isEqualTo(resolved);
        assertThat(AopTestUtils.<Object>getTargetObject(holderProxy)).isSameAs(firstStepHolder);

        writerProxy.open(new ExecutionContext());
        try {
          String expectedFileName =
              "ACTIVE_LOANS_REPORT_"
                  + resolved.format(DateTimeFormatter.ofPattern("yyyyMMdd"))
                  + ".csv";
          assertThat(tempDir.resolve(expectedFileName)).exists();
        } finally {
          writerProxy.close();
        }
      } finally {
        StepSynchronizationManager.close();
      }

      JobExecution jobExecution2 =
          new JobExecution(2L, new JobInstance(2L, "loanReportJob"), blankDateParams);
      StepExecution step2 = new StepExecution(2L, "loanReportStep", jobExecution2);
      StepSynchronizationManager.register(step2);
      try {
        ActiveLoansReportJobConfig.ReportDateHolder secondStepHolder =
            AopTestUtils.getTargetObject(
                context.getBean(ActiveLoansReportJobConfig.ReportDateHolder.class));
        assertThat(secondStepHolder).isNotSameAs(firstStepHolder);
      } finally {
        StepSynchronizationManager.close();
      }
    }
  }

  @Test
  @DisplayName("Step-scoped processor and writer preserve supplied reportDate")
  void shouldPreserveSuppliedReportDateForProcessorAndWriter(@TempDir Path tempDir) {
    try (AnnotationConfigApplicationContext context = createStepScopeContext()) {
      JobParameters suppliedDateParams =
          new JobParametersBuilder()
              .addString("reportDate", "2026-10-15")
              .addString("outputPath", tempDir.toString())
              .toJobParameters();

      JobExecution jobExecution =
          new JobExecution(1L, new JobInstance(1L, "loanReportJob"), suppliedDateParams);
      StepExecution stepExecution = new StepExecution(1L, "loanReportStep", jobExecution);

      StepSynchronizationManager.register(stepExecution);
      try {
        ItemProcessor<com.kefir.entities.Loan, LoanReportLine> processorProxy =
            context.getBean("loanProcessor", ItemProcessor.class);
        FlatFileItemWriter<LoanReportLine> writerProxy =
            context.getBean("loanFileWriter", FlatFileItemWriter.class);

        LoanReportProcessor processorTarget = AopTestUtils.getTargetObject(processorProxy);
        assertThat(processorTarget.getReportDate()).isEqualTo(LocalDate.of(2026, 10, 15));

        writerProxy.open(new ExecutionContext());
        try {
          assertThat(tempDir.resolve("ACTIVE_LOANS_REPORT_20261015.csv")).exists();
        } finally {
          writerProxy.close();
        }
      } finally {
        StepSynchronizationManager.close();
      }
    }
  }

  private AnnotationConfigApplicationContext createStepScopeContext() {
    AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
    context.registerBean(StepScope.class, StepScope::new);
    context.registerBean(DatabaseCheckListener.class, () -> mock(DatabaseCheckListener.class));
    context.registerBean(JobRepository.class, () -> mock(JobRepository.class));
    context.registerBean(
        PlatformTransactionManager.class, () -> mock(PlatformTransactionManager.class));
    context.registerBean(EntityManagerFactory.class, () -> mock(EntityManagerFactory.class));
    context.register(ActiveLoansReportJobConfig.class);
    context.refresh();
    return context;
  }
}
