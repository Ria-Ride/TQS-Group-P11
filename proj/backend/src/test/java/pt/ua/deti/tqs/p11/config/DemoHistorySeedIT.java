package pt.ua.deti.tqs.p11.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.application.booking.TouristDashboard;
import pt.ua.deti.tqs.p11.application.booking.TouristDashboardUseCase;
import pt.ua.deti.tqs.p11.application.fleet.FleetOverviewUseCase;
import pt.ua.deti.tqs.p11.application.kpi.BusinessKpis;
import pt.ua.deti.tqs.p11.application.kpi.ClientKpiUseCase;
import pt.ua.deti.tqs.p11.application.kpi.DailyUses;
import pt.ua.deti.tqs.p11.application.kpi.HubKpis;
import pt.ua.deti.tqs.p11.application.maintenance.TicketRepository;

/**
 * KAN-752 acceptance: on a fresh start with the demo fleet and history, every dashboard has values
 * (US07 tourist, US12 operator, US15 client manager), and a restart adds nothing. Everything the
 * seeding made is removed afterwards, so the rest of the suite starts from an empty fleet.
 */
@SpringBootTest(
    properties = {
      "app.demo.seed-fleet=true",
      "app.demo.seed-history=true",
      "app.demo.history.tourist-email=tourist.it@demo.example",
      "app.demo.history.tourist-password=Only-for-this-test-1"
    })
@Import(TestcontainersConfiguration.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class DemoHistorySeedIT {

  @Autowired private JdbcTemplate jdbc;
  @Autowired private ApplicationRunner demoHistory;
  @Autowired private ClientKpiUseCase kpis;
  @Autowired private TouristDashboardUseCase touristDashboard;
  @Autowired private FleetOverviewUseCase fleetOverview;
  @Autowired private TicketRepository tickets;

  private int count(String table) {
    return jdbc.queryForObject("SELECT COUNT(*) FROM " + table, Integer.class);
  }

  @AfterAll
  void removeTheDemoData() {
    jdbc.update("DELETE FROM payments");
    jdbc.update("DELETE FROM bookings");
    jdbc.update("DELETE FROM passes");
    jdbc.update("DELETE FROM maintenance_tickets");
    jdbc.update("DELETE FROM vehicle_state_changes");
    jdbc.update("DELETE FROM vehicles");
    jdbc.update("DELETE FROM hubs");
    jdbc.update("DELETE FROM users WHERE email LIKE '%@demo.example'");
  }

  @Test
  void clientManagerKpis_haveValues_andHub06IsBelowTheSla() {
    BusinessKpis business = kpis.business(null, null, null);

    assertThat(business.hubs()).hasSize(6);
    assertThat(business.hubs())
        .allSatisfy(hub -> assertThat(hub.tally().availabilityPercent()).isPresent());
    assertThat(business.hubs())
        .filteredOn(HubKpis::belowSla)
        .extracting(hub -> hub.hub().code().value())
        .containsExactly("hub-06");
    assertThat(business.usesPerDay().stream().mapToInt(DailyUses::uses).sum()).isPositive();
    assertThat(business.averageTimeToRepair()).isPresent();
  }

  @Test
  void operatorDashboard_hasOpenTickets() {
    assertThat(tickets.findOpen()).hasSizeGreaterThanOrEqualTo(2);
    assertThat(fleetOverview.overview().hubs()).hasSize(6);
  }

  @Test
  void demoTourist_hasPastRides() {
    UUID tourist =
        jdbc.queryForObject(
            "SELECT id FROM users WHERE email = 'tourist.it@demo.example'", UUID.class);

    TouristDashboard dashboard = touristDashboard.dashboardOf(tourist, 0, 10);

    assertThat(dashboard.past().totalItems()).isPositive();
  }

  @Test
  void runningItAgain_addsNothing() throws Exception {
    int bookings = count("bookings");
    int history = count("vehicle_state_changes");

    demoHistory.run(null);

    assertThat(count("bookings")).isEqualTo(bookings);
    assertThat(count("vehicle_state_changes")).isEqualTo(history);
  }
}
