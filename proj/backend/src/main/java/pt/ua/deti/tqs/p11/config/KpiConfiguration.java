package pt.ua.deti.tqs.p11.config;

import io.micrometer.core.instrument.MeterRegistry;
import java.time.Clock;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import pt.ua.deti.tqs.p11.adapter.metrics.ApiMetricsFilter;
import pt.ua.deti.tqs.p11.adapter.metrics.MicrometerTechnicalMetrics;
import pt.ua.deti.tqs.p11.application.booking.BookingRepository;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleStateChangeRepository;
import pt.ua.deti.tqs.p11.application.kpi.ClientKpiUseCase;
import pt.ua.deti.tqs.p11.application.kpi.ServiceLevelRepository;
import pt.ua.deti.tqs.p11.application.kpi.ServiceLevelUseCase;
import pt.ua.deti.tqs.p11.application.maintenance.TicketRepository;

/** Wiring of the client manager's KPIs (US15) and of the technical metrics they show. */
@Configuration
@EnableConfigurationProperties(SloProperties.class)
class KpiConfiguration {

  @Bean
  MicrometerTechnicalMetrics technicalMetrics(MeterRegistry registry, Clock clock) {
    return new MicrometerTechnicalMetrics(registry, clock);
  }

  /**
   * Runs first, before Spring Security, so requests refused with 401 or 403 are timed and counted
   * too: they are answers of the API like any other.
   */
  @Bean
  FilterRegistrationBean<ApiMetricsFilter> apiMetricsFilter(
      MicrometerTechnicalMetrics metrics, Clock clock) {
    FilterRegistrationBean<ApiMetricsFilter> registration =
        new FilterRegistrationBean<>(new ApiMetricsFilter(metrics, clock));
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }

  @Bean
  ServiceLevelUseCase serviceLevelUseCase(ServiceLevelRepository serviceLevels) {
    return new ServiceLevelUseCase(serviceLevels);
  }

  @Bean
  ClientKpiUseCase clientKpiUseCase(
      VehicleStateChangeRepository history,
      BookingRepository bookings,
      TicketRepository tickets,
      HubRepository hubs,
      ServiceLevelRepository serviceLevels,
      MicrometerTechnicalMetrics metrics,
      SloProperties slo,
      Clock clock) {
    return new ClientKpiUseCase(
        history, bookings, tickets, hubs, serviceLevels, metrics, slo.toSlo(), clock);
  }
}
