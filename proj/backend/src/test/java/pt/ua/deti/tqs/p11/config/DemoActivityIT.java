package pt.ua.deti.tqs.p11.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.adapter.in.scheduling.DemoActivityJob;
import pt.ua.deti.tqs.p11.application.fleet.VehicleRepository;
import pt.ua.deti.tqs.p11.application.maintenance.OpenTicketCommand;
import pt.ua.deti.tqs.p11.application.maintenance.TicketManagementUseCase;
import pt.ua.deti.tqs.p11.application.maintenance.TicketRepository;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;
import pt.ua.deti.tqs.p11.domain.maintenance.TicketState;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.Role;
import pt.ua.deti.tqs.p11.domain.user.User;

/**
 * KAN-2351: with app.demo.activity.enabled the personas are wired to the real use cases and
 * database. The schedules are set a day apart, so only the test decides when Rui and Inês work.
 * Everything the test made is removed afterwards, so the rest of the suite starts from an empty
 * fleet.
 */
@SpringBootTest(
    properties = {
      "app.demo.seed-fleet=true",
      "app.demo.activity.enabled=true",
      "app.demo.activity.initial-delay=P1D",
      "app.demo.activity.technician-email=ines.it@demo.example"
    })
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DemoActivityIT {

  @Autowired private DemoActivityJob job;
  @Autowired private UserRepository users;
  @Autowired private VehicleRepository vehicles;
  @Autowired private TicketManagementUseCase management;
  @Autowired private TicketRepository tickets;
  @Autowired private JdbcTemplate jdbc;

  @AfterAll
  void removeWhatTheTestMade() {
    jdbc.update("DELETE FROM maintenance_tickets");
    jdbc.update("DELETE FROM vehicle_state_changes");
    jdbc.update("DELETE FROM vehicles");
    jdbc.update("DELETE FROM hubs");
    jdbc.update("DELETE FROM users WHERE email LIKE '%.it@demo.example'");
  }

  @Test
  void operatorThenTechnician_assignAndStartAnOpenTicket() {
    User ines =
        users.save(
            User.account(
                UUID.randomUUID(),
                "Inês Duarte",
                new EmailAddress("ines.it@demo.example"),
                "x",
                Role.OPERATOR,
                true));
    User rui =
        users.save(
            User.account(
                UUID.randomUUID(),
                "Rui Carvalho",
                new EmailAddress("rui.it@demo.example"),
                "x",
                Role.OPERATOR,
                false));
    UUID vehicleId = vehicles.findAll().getFirst().id();
    MaintenanceTicket opened =
        management.open(
            new OpenTicketCommand(vehicleId, "FLAT_TIRE", "Rear tyre is flat", rui.id()));

    job.operator();
    assertThat(tickets.findById(opened.id()).orElseThrow())
        .satisfies(ticket -> {
          assertThat(ticket.state()).isEqualTo(TicketState.ASSIGNED);
          assertThat(ticket.assignedTechnician()).contains(ines.id());
        });

    job.technician();
    assertThat(tickets.findById(opened.id()).orElseThrow().state())
        .isEqualTo(TicketState.IN_PROGRESS);
  }

  /** Helena and Martha are wired too; with no account and no KPIs to fail on, nothing breaks. */
  @Test
  void touristAndClientManager_runWithoutFailing() {
    assertThatCode(job::tourist).doesNotThrowAnyException();
    assertThatCode(job::clientManager).doesNotThrowAnyException();
  }
}
