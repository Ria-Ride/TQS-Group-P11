package pt.ua.deti.tqs.p11.config;

import java.time.Clock;
import java.util.Random;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import pt.ua.deti.tqs.p11.adapter.in.demo.ClientManagerPersona;
import pt.ua.deti.tqs.p11.adapter.in.demo.OperatorPersona;
import pt.ua.deti.tqs.p11.adapter.in.demo.TechnicianPersona;
import pt.ua.deti.tqs.p11.adapter.in.demo.TouristPersona;
import pt.ua.deti.tqs.p11.adapter.in.scheduling.DemoActivityJob;
import pt.ua.deti.tqs.p11.application.booking.EndUseUseCase;
import pt.ua.deti.tqs.p11.application.booking.ManageBookingUseCase;
import pt.ua.deti.tqs.p11.application.booking.StartUseUseCase;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleSearchUseCase;
import pt.ua.deti.tqs.p11.application.kpi.ClientKpiUseCase;
import pt.ua.deti.tqs.p11.application.maintenance.TechnicianTicketsUseCase;
import pt.ua.deti.tqs.p11.application.maintenance.TicketManagementUseCase;
import pt.ua.deti.tqs.p11.application.pass.PassPurchaseUseCase;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;

/**
 * The demo personas at work (KAN-2351). Only when app.demo.activity.enabled is true, which
 * docker-compose.deploy.yml sets for staging and production: local runs, tests, E2E, DAST and load
 * tests keep a fleet that changes only when they act. The personas use the same use cases as the
 * people they stand for.
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.demo.activity", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(DemoActivityProperties.class)
class DemoActivityConfiguration {

  @Bean
  OperatorPersona demoOperator(
      TicketManagementUseCase tickets, UserRepository users, DemoActivityProperties properties) {
    return new OperatorPersona(tickets, users, new EmailAddress(properties.technicianEmail()));
  }

  @Bean
  TechnicianPersona demoTechnician(
      TechnicianTicketsUseCase tickets,
      UserRepository users,
      DemoActivityProperties properties,
      Clock clock) {
    return new TechnicianPersona(
        tickets,
        users,
        new EmailAddress(properties.technicianEmail()),
        clock,
        new Random(properties.seed()),
        properties.shortestRepair(),
        properties.longestRepair());
  }

  @Bean
  TouristPersona demoTourist(
      UserRepository users,
      PassPurchaseUseCase passes,
      HubRepository hubs,
      VehicleSearchUseCase search,
      StartUseUseCase rides,
      ManageBookingUseCase bookings,
      EndUseUseCase ends,
      VehicleRepository vehicles,
      DemoActivityProperties properties,
      Clock clock) {
    return new TouristPersona(
        new TouristPersona.Ports(users, passes, hubs, search, rides, bookings, ends, vehicles),
        new EmailAddress(properties.touristEmail()),
        clock,
        new Random(properties.seed() + 1),
        properties.shortestRide(),
        properties.longestRide(),
        properties.rideInterval());
  }

  @Bean
  ClientManagerPersona demoClientManager(ClientKpiUseCase kpis) {
    return new ClientManagerPersona(kpis);
  }

  @Bean
  DemoActivityJob demoActivityJob(
      OperatorPersona operator,
      TechnicianPersona technician,
      TouristPersona tourist,
      ClientManagerPersona clientManager) {
    return new DemoActivityJob(operator, technician, tourist, clientManager);
  }
}
