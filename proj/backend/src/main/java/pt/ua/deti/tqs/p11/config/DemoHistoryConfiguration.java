package pt.ua.deti.tqs.p11.config;

import java.time.Clock;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import pt.ua.deti.tqs.p11.application.TransactionRunner;
import pt.ua.deti.tqs.p11.application.billing.PaymentRepository;
import pt.ua.deti.tqs.p11.application.booking.BookingRepository;
import pt.ua.deti.tqs.p11.application.demo.SeedDemoHistoryUseCase;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleStateChangeRepository;
import pt.ua.deti.tqs.p11.application.maintenance.TicketRepository;
import pt.ua.deti.tqs.p11.application.pass.PassRepository;
import pt.ua.deti.tqs.p11.application.pass.PassTypeRepository;
import pt.ua.deti.tqs.p11.application.rules.RulesOfUseRepository;
import pt.ua.deti.tqs.p11.application.telemetry.FaultReportListener;
import pt.ua.deti.tqs.p11.application.user.PasswordHasher;
import pt.ua.deti.tqs.p11.application.user.UserRepository;

/**
 * The demo history (KAN-752): days of rides, repairs and tickets before today, so the dashboards
 * show meaningful values on a fresh deploy. Only when app.demo.seed-history is true (Docker Compose
 * turns it on); it needs the demo fleet, so it runs after it.
 */
@Configuration
@ConditionalOnProperty(prefix = "app.demo", name = "seed-history", havingValue = "true")
@EnableConfigurationProperties(DemoHistoryProperties.class)
class DemoHistoryConfiguration {

  private static final Logger LOG = LoggerFactory.getLogger(DemoHistoryConfiguration.class);

  /** After the demo fleet ({@link DemoFleetConfiguration#ORDER}). */
  static final int ORDER = DemoFleetConfiguration.ORDER + 1;

  @Bean
  SeedDemoHistoryUseCase seedDemoHistoryUseCase(
      VehicleRepository vehicles,
      HubRepository hubs,
      VehicleStateChangeRepository history,
      BookingRepository bookings,
      PaymentRepository payments,
      PassRepository passes,
      PassTypeRepository passTypes,
      RulesOfUseRepository rules,
      TicketRepository tickets,
      UserRepository users,
      PasswordHasher passwordHasher,
      FaultReportListener faults,
      DemoHistoryProperties properties,
      Clock clock) {
    return new SeedDemoHistoryUseCase(
        new SeedDemoHistoryUseCase.Ports(
            vehicles,
            hubs,
            history,
            bookings,
            payments,
            passes,
            passTypes,
            rules,
            tickets,
            users,
            passwordHasher,
            faults),
        clock,
        UUID::randomUUID,
        properties.seed());
  }

  /**
   * The past is written in one transaction, so a failure leaves nothing half done and the next
   * start tries again. The faults reported now open their tickets in their own transactions.
   */
  @Bean
  @Order(ORDER)
  ApplicationRunner demoHistory(
      SeedDemoHistoryUseCase seed,
      DemoHistoryProperties properties,
      TransactionRunner transactions) {
    return args -> {
      if (properties.tourist().isEmpty()) {
        LOG.info(
            "Demo history: no demo tourist (set DEMO_TOURIST_EMAIL and DEMO_TOURIST_PASSWORD)");
      }
      transactions.inTransaction(() -> seed.seed(properties.tourist()));
    };
  }
}
