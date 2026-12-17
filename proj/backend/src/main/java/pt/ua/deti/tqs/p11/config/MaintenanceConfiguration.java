package pt.ua.deti.tqs.p11.config;

import java.time.Clock;
import java.util.UUID;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import pt.ua.deti.tqs.p11.application.TransactionRunner;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.OpenTickets;
import pt.ua.deti.tqs.p11.application.fleet.VehicleCommandPort;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleStateChangeRepository;
import pt.ua.deti.tqs.p11.application.maintenance.FaultBookingCancellation;
import pt.ua.deti.tqs.p11.application.maintenance.OpenFaultTicketUseCase;
import pt.ua.deti.tqs.p11.application.maintenance.TechnicianTicketsUseCase;
import pt.ua.deti.tqs.p11.application.maintenance.TicketManagementUseCase;
import pt.ua.deti.tqs.p11.application.maintenance.TicketRepository;
import pt.ua.deti.tqs.p11.application.maintenance.TicketsOfVehicle;
import pt.ua.deti.tqs.p11.application.user.TicketsInProgress;
import pt.ua.deti.tqs.p11.application.user.UserRepository;

/** Wires the maintenance use cases (US10) to their adapters (ports and adapters). */
@Configuration
@EnableConfigurationProperties(MaintenanceProperties.class)
class MaintenanceConfiguration {

  /** BR16: fleet activates and retires vehicles; maintenance answers for their open tickets. */
  @Bean
  OpenTickets openTickets(TicketRepository tickets) {
    return new TicketsOfVehicle(tickets);
  }

  /** KAN-2396: the accounts ask whether a technician can stop; maintenance answers. */
  @Bean
  TicketsInProgress ticketsInProgress(TicketRepository tickets) {
    return tickets::existsInProgressAssignedTo;
  }

  @Bean
  OpenFaultTicketUseCase openFaultTicketUseCase(
      TicketRepository tickets,
      VehicleRepository vehicles,
      VehicleStateChangeRepository history,
      FaultBookingCancellation bookings,
      MaintenanceProperties properties,
      Clock clock) {
    return new OpenFaultTicketUseCase(
        tickets, vehicles, history, bookings, properties.sla(), clock, UUID::randomUUID);
  }

  @Bean
  TechnicianTicketsUseCase technicianTicketsUseCase(
      TicketRepository tickets,
      VehicleRepository vehicles,
      HubRepository hubs,
      VehicleStateChangeRepository history,
      VehicleCommandPort commands,
      TransactionRunner transactions,
      Clock clock) {
    return new TechnicianTicketsUseCase(
        tickets, vehicles, hubs, history, commands, transactions, clock);
  }

  @Bean
  TicketManagementUseCase ticketManagementUseCase(
      TicketRepository tickets,
      UserRepository users,
      VehicleRepository vehicles,
      OpenFaultTicketUseCase opener,
      TransactionRunner transactions) {
    return new TicketManagementUseCase(tickets, users, vehicles, opener, transactions);
  }
}
