package pt.ua.deti.tqs.p11.acceptance;

import static org.assertj.core.api.Assertions.assertThat;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.After;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import pt.ua.deti.tqs.p11.support.ApiClient;
import pt.ua.deti.tqs.p11.support.ApiClient.Registered;
import pt.ua.deti.tqs.p11.support.FleetApi;
import pt.ua.deti.tqs.p11.support.ShiftableClock;

/**
 * Steps for US15 (KAN-67): the client manager's KPIs, run against the real API and database.
 *
 * <p>The KPIs are about the past (days of history, uses and repairs), which no API can create, so
 * the vehicles are registered through the API and their history, uses and closed tickets are then
 * written to the database as they would have been recorded. Bookings and tickets are removed by the
 * cleaning hooks of BookingSteps and MaintenanceSteps, vehicles and hubs by FleetSteps. Hubs are
 * created by FleetSteps; states are written as in the Product Specs (InUse).
 */
public class KpiSteps {

  private static final String PASSWORD = "Passw0rd!";

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;
  @Autowired private ShiftableClock clock;

  private FleetApi manager;
  private FleetApi operator;
  private UUID operatorId;
  private int vehicles;
  private Map<String, Object> kpis;
  private ResponseEntity<Map<String, Object>> lastResponse;

  /** Back to the seeded availability target, for the scenarios that follow. */
  @After("@REQ_KAN-67")
  public void restoreTheServiceLevel() {
    jdbc.update("UPDATE service_level SET availability_target = 90.0");
  }

  // ------------------------------------------------------------- accounts and helpers

  private FleetApi account(String name, String email, String role) {
    RestClient http = ApiClient.forPort(port);
    Registered registered = ApiClient.registerGuest(http, name, email, PASSWORD);
    jdbc.update("UPDATE users SET role = ? WHERE id = ?", role, registered.id());
    if ("OPERATOR".equals(role)) {
      operatorId = registered.id();
    }
    return new FleetApi(http, registered.token());
  }

  /**
   * The client manager of these steps, with its own email; "a client manager is logged in" is
   * US14's.
   */
  private FleetApi manager() {
    if (manager == null) {
      manager = account("Lia Matos", "lia.matos.kpi@example.com", "CLIENT_MANAGER");
    }
    return manager;
  }

  private FleetApi operator() {
    if (operator == null) {
      operator = account("Nuno Reis", "nuno.reis.kpi@example.com", "OPERATOR");
    }
    return operator;
  }

  private UUID hubId(String code) {
    return jdbc.queryForObject("SELECT id FROM hubs WHERE code = ?", UUID.class, code);
  }

  /** "InUse" in the scenarios, "IN_USE" in the database. */
  private static String dbState(String state) {
    return state.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase();
  }

  /** Registers a vehicle at the hub and forgets the history the registration recorded today. */
  private UUID vehicleAt(String code, String hub) {
    UUID vehicle = operator().bike(code, hubId(hub));
    jdbc.update("DELETE FROM vehicle_state_changes WHERE vehicle_id = ?", vehicle);
    return vehicle;
  }

  private UUID anotherVehicleAt(String hub) {
    vehicles++;
    return vehicleAt("kpi-bike-%04d".formatted(vehicles), hub);
  }

  private void recordChange(UUID vehicle, String from, String to, Instant at, UUID hub) {
    jdbc.update(
        "INSERT INTO vehicle_state_changes (vehicle_id, from_state, to_state, changed_at, hub_id)"
            + " VALUES (?, ?, ?, ?, ?)",
        vehicle,
        from,
        to,
        Timestamp.from(at),
        hub);
  }

  /** Each row is a change to that state at that UTC time; the first comes from Deactivated. */
  private void recordHistory(UUID vehicle, String day, List<Map<String, String>> rows, String hub) {
    String previous = "DEACTIVATED";
    for (Map<String, String> row : rows) {
      String state = dbState(row.get("state"));
      Instant at =
          LocalDate.parse(day).atTime(LocalTime.parse(row.get("at"))).toInstant(ZoneOffset.UTC);
      String rowHub = row.getOrDefault("hub", hub);
      recordChange(vehicle, state.equals(previous) ? null : previous, state, at, hubId(rowHub));
      previous = state;
    }
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> hubRow(String code) {
    return ((List<Map<String, Object>>) kpis.get("hubs"))
        .stream()
            .filter(hub -> code.equals(hub.get("code")))
            .findFirst()
            .orElseThrow(() -> new AssertionError("The KPIs have no hub " + code));
  }

  private static BigDecimal decimal(Object json) {
    return json == null ? null : new BigDecimal(json.toString());
  }

  private void openKpis(String query) {
    ResponseEntity<Map<String, Object>> response = manager().get("/kpis" + query);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    kpis = response.getBody();
  }

  // ------------------------------------------------------------- history and time

  @Given("vehicle {string} of hub {string} has this history on {string}:")
  public void vehicleOfHubHasThisHistory(String code, String hub, String day, DataTable rows) {
    recordHistory(vehicleAt(code, hub), day, rows.asMaps(), hub);
  }

  @Given("vehicle {string} has this history on {string}:")
  public void vehicleHasThisHistory(String code, String day, DataTable rows) {
    List<Map<String, String>> history = rows.asMaps();
    String firstHub = history.get(0).get("hub");
    recordHistory(vehicleAt(code, firstHub), day, history, firstHub);
  }

  @Given("it is {string}")
  public void itIs(String instant) {
    clock.fixAt(Instant.parse(instant));
  }

  // ------------------------------------------------------------- uses and repairs

  /** A use is a booking that started; it is still Active, as the KPIs do not look at its end. */
  @Given("these uses started:")
  public void theseUsesStarted(DataTable uses) {
    UUID account = operatorAccount();
    UUID passType = jdbc.queryForObject("SELECT id FROM pass_types LIMIT 1", UUID.class);
    for (Map<String, String> use : uses.asMaps()) {
      Instant start = Instant.parse(use.get("at"));
      UUID pass = UUID.randomUUID();
      jdbc.update(
          "INSERT INTO passes (id, account_id, pass_type_id, price, valid_from, valid_to)"
              + " VALUES (?, ?, ?, 10.00, ?, ?)",
          pass,
          account,
          passType,
          Timestamp.from(start.minusSeconds(3600)),
          Timestamp.from(start.plusSeconds(86_400)));
      jdbc.update(
          "INSERT INTO bookings (id, account_id, vehicle_id, pass_id, start_hub_id, planned_start,"
              + " planned_end, deposit_reference, deposit_amount, start_window_seconds,"
              + " overtime_grace_seconds, overtime_block_seconds, overtime_price_per_block, state,"
              + " started_at, repositioning_window_seconds)"
              + " VALUES (?, ?, ?, ?, ?, ?, ?, 'au_kpi', 0, 0, 0, 1800, 0, 'ACTIVE', ?, 0)",
          UUID.randomUUID(),
          account,
          anotherVehicleAt(use.get("hub")),
          pass,
          hubId(use.get("hub")),
          Timestamp.from(start),
          Timestamp.from(start.plusSeconds(1800)),
          Timestamp.from(start));
    }
  }

  /**
   * The hub of a repair is where its vehicle entered Maintenance, so that change is recorded too.
   */
  @Given("these tickets were closed:")
  public void theseTicketsWereClosed(DataTable tickets) {
    UUID technician = operatorAccount();
    for (Map<String, String> ticket : tickets.asMaps()) {
      Instant opened = Instant.parse(ticket.get("opened"));
      Instant closed = Instant.parse(ticket.get("closed"));
      UUID vehicle = anotherVehicleAt(ticket.get("hub"));
      UUID hub = hubId(ticket.get("hub"));
      recordChange(vehicle, "AVAILABLE", "MAINTENANCE", opened, hub);
      recordChange(vehicle, "MAINTENANCE", "AVAILABLE", closed, hub);
      jdbc.update(
          "INSERT INTO maintenance_tickets (id, vehicle_id, fault_code, state, opened_at,"
              + " sla_deadline, technician_id, closed_at, work_done)"
              + " VALUES (?, ?, 'FLAT_TIRE', 'CLOSED', ?, ?, ?, ?, 'Replaced the tyre')",
          UUID.randomUUID(),
          vehicle,
          Timestamp.from(opened),
          Timestamp.from(opened.plusSeconds(86_400)),
          technician,
          Timestamp.from(closed));
    }
  }

  private UUID operatorAccount() {
    operator();
    return operatorId;
  }

  // ------------------------------------------------------------- the client manager

  @When("the client manager opens the KPIs from {string} to {string}")
  public void theClientManagerOpensTheKpis(String from, String to) {
    openKpis("?from=" + from + "&to=" + to);
  }

  @When("the client manager opens the KPIs of hub {string} from {string} to {string}")
  public void theClientManagerOpensTheKpisOfHub(String hub, String from, String to) {
    openKpis("?from=" + from + "&to=" + to + "&hubId=" + hubId(hub));
  }

  @When("the client manager sets the availability target to {bigdecimal} %")
  public void theClientManagerSetsTheAvailabilityTarget(BigDecimal target) {
    lastResponse =
        manager().send(HttpMethod.PUT, "/service-level", Map.of("availabilityTarget", target));
  }

  @Then("the service level is {word}")
  public void theServiceLevelIs(String outcome) {
    HttpStatus expected =
        switch (outcome) {
          case "accepted" -> HttpStatus.OK;
          case "refused" -> HttpStatus.BAD_REQUEST;
          default -> throw new IllegalArgumentException("accepted or refused: " + outcome);
        };
    assertThat(lastResponse.getStatusCode()).isEqualTo(expected);
  }

  @Then("hub {string} has availability {bigdecimal} % and utilization {bigdecimal} %")
  public void hubHasAvailabilityAndUtilization(
      String code, BigDecimal availability, BigDecimal utilization) {
    Map<String, Object> hub = hubRow(code);

    assertThat(decimal(hub.get("availability"))).isEqualByComparingTo(availability);
    assertThat(decimal(hub.get("utilization"))).isEqualByComparingTo(utilization);
  }

  /** BR22: "compliant" or "below the SLA". */
  @Then("hub {string} has availability {bigdecimal} % and is {}")
  public void hubHasAvailabilityAndIs(String code, BigDecimal availability, String shownAs) {
    boolean below =
        switch (shownAs) {
          case "compliant" -> false;
          case "below the SLA" -> true;
          default -> throw new IllegalArgumentException("compliant or below the SLA: " + shownAs);
        };
    Map<String, Object> hub = hubRow(code);

    assertThat(decimal(hub.get("availability"))).isEqualByComparingTo(availability);
    assertThat(hub.get("belowSla")).isEqualTo(below);
  }

  @Then("the uses per day are:")
  public void theUsesPerDayAre(DataTable expected) {
    List<Map<String, Object>> expectedDays =
        expected.asMaps().stream()
            .map(row ->
                Map.<String, Object>of(
                    "day", row.get("day"), "uses", Integer.valueOf(row.get("uses"))))
            .toList();

    assertThat(kpis.get("usesPerDay")).isEqualTo(expectedDays);
  }

  @Then("the average time to repair is {bigdecimal} hours")
  public void theAverageTimeToRepairIs(BigDecimal hours) {
    assertThat(decimal(kpis.get("averageTimeToRepairHours"))).isEqualByComparingTo(hours);
  }

  // ------------------------------------------------------------- technical metrics

  @Given("the platform has answered some requests")
  public void thePlatformHasAnsweredSomeRequests() {
    for (int i = 0; i < 3; i++) {
      assertThat(manager().get("/service-level").getStatusCode()).isEqualTo(HttpStatus.OK);
    }
  }

  @When("the client manager opens the technical metrics")
  public void theClientManagerOpensTheTechnicalMetrics() {
    ResponseEntity<Map<String, Object>> response = manager().get("/kpis/technical");
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    kpis = response.getBody();
  }

  /** The values depend on the machine; what is checked is that requests were measured. */
  @Then("they see the API latency, the error rate and the telemetry lag")
  @SuppressWarnings("unchecked")
  public void theySeeTheMetrics() {
    assertThat(kpis).containsKeys("since", "apiLatencyP95", "errorRate", "telemetryLag");
    assertThat(((Map<String, Object>) kpis.get("apiLatencyP95")).get("value")).isNotNull();
    assertThat(((Map<String, Object>) kpis.get("errorRate")).get("value")).isNotNull();
  }

  @Then("each is shown against its SLO:")
  @SuppressWarnings("unchecked")
  public void eachIsShownAgainstItsSlo(DataTable slos) {
    for (Map<String, String> row : slos.asMaps()) {
      Map<String, Object> metric = (Map<String, Object>) kpis.get(row.get("metric"));
      assertThat(decimal(metric.get("slo")))
          .as(row.get("metric"))
          .isEqualByComparingTo(row.get("slo"));
    }
  }
}
