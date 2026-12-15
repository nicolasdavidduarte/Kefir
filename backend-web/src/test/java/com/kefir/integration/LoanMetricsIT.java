package com.kefir.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.kefir.config.metrics.LoanMetrics;
import com.kefir.config.metrics.MetricsConfig;
import io.micrometer.core.aop.CountedAspect;
import io.micrometer.core.aop.TimedAspect;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

class LoanMetricsIT extends IntegrationTestBase {

  @Autowired private ApplicationContext context;

  @Autowired private MeterRegistry meterRegistry;

  @Test
  void registersLoanGaugesWhenMeterRegistryIsAvailable() {
    assertThat(context.getBeanNamesForType(LoanMetrics.class)).isNotEmpty();
    assertThat(meterRegistry.find("loan_active_count").gauge()).isNotNull();
    assertThat(meterRegistry.find("loan_inactive_count").gauge()).isNotNull();
  }

  @Test
  void registersMetricsConfigBeansWhenMeterRegistryIsAvailable() {
    assertThat(context.getBeanNamesForType(MetricsConfig.class)).isNotEmpty();
    assertThat(context.getBeanNamesForType(TimedAspect.class)).isNotEmpty();
    assertThat(context.getBeanNamesForType(CountedAspect.class)).isNotEmpty();
    assertThat(meterRegistry.find("loan.get").timer()).isNotNull();
  }
}
