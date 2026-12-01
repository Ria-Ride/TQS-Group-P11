package pt.ua.deti.tqs.p11.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.util.List;
import java.util.Map;
import org.assertj.core.groups.Tuple;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import pt.ua.deti.tqs.p11.support.ApiClient;
import pt.ua.deti.tqs.p11.support.ApiClient.Registered;
import pt.ua.deti.tqs.p11.support.FleetApi;

/**
 * Steps for US12 (KAN-64): what the operator dashboard reads, GET /fleet/overview and GET /tickets,
 * run against the real API and database. The fleet is set up by FleetSteps and the tickets by
 * MaintenanceSteps; the access scenarios use the steps of US13. States are written as in the
 * Product Specs (InUse) and read as in the API (IN_USE).
 */
public class OperatorDashboardSteps {

  private static final String PASSWORD = "Passw0rd!";

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;

  private FleetApi operator;
  private Map<String, Object> overview;
  private List<Map<String, Object>> tickets;

  /** An operator of its own, as the other step classes have; created on first use. */
  private FleetApi operator() {
    if (operator == null) {
      RestClient http = ApiClient.forPort(port);
      Registered sofia =
          ApiClient.registerGuest(http, "Sofia Dias", "sofia.dias@example.com", PASSWORD);
      jdbc.update("UPDATE users SET role = 'OPERATOR' WHERE id = ?", sofia.id());
      operator = new FleetApi(http, sofia.token());
    }
    return operator;
  }

  /** "InUse" in the scenarios, "IN_USE" in the API. */
  private static String apiState(String state) {
    return state.replaceAll("([a-z])([A-Z])", "$1_$2").toUpperCase();
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> mapOf(Object json) {
    return (Map<String, Object>) json;
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> hubs() {
    return (List<Map<String, Object>>) overview.get("hubs");
  }

  private Map<String, Object> hub(String code) {
    return hubs().stream()
        .filter(hub -> code.equals(hub.get("code")))
        .findFirst()
        .orElseThrow(() -> new AssertionError("The overview has no hub " + code));
  }

  private String vehicleCode(Object vehicleId) {
    return jdbc.queryForObject(
        "SELECT code FROM vehicles WHERE id = ?::uuid", String.class, vehicleId);
  }

  /** The email of the assigned technician, or "" when the ticket is not assigned yet. */
  private String technicianEmail(Object technicianId) {
    return technicianId == null
        ? ""
        : jdbc.queryForObject(
            "SELECT email FROM users WHERE id = ?::uuid", String.class, technicianId);
  }

  // ------------------------------------------------------------- fleet status

  @When("the operator opens the fleet overview")
  public void theOperatorOpensTheFleetOverview() {
    ResponseEntity<Map<String, Object>> response = operator().get("/fleet/overview");
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    overview = response.getBody();
  }

  @Then("the fleet has this many vehicles per state:")
  public void theFleetHasThisManyVehiclesPerState(DataTable expected) {
    Map<String, Object> byState = mapOf(overview.get("vehiclesByState"));
    expected
        .asMaps()
        .get(0)
        .forEach((state, count) ->
            assertThat(byState).containsEntry(apiState(state), Integer.valueOf(count)));
  }

  @Then("the overview shows these hubs:")
  public void theOverviewShowsTheseHubs(DataTable expected) {
    Tuple[] rows =
        expected.asMaps().stream()
            .map(row ->
                tuple(
                    row.get("hub"),
                    Integer.valueOf(row.get("capacity")),
                    Integer.valueOf(row.get("held")),
                    Map.of(
                        "DEACTIVATED", Integer.valueOf(row.get("Deactivated")),
                        "AVAILABLE", Integer.valueOf(row.get("Available")),
                        "RESERVED", Integer.valueOf(row.get("Reserved")),
                        "MAINTENANCE", Integer.valueOf(row.get("Maintenance")))))
            .toArray(Tuple[]::new);

    assertThat(hubs())
        .extracting(
            hub -> hub.get("code"),
            hub -> hub.get("capacity"),
            hub -> hub.get("vehiclesHeld"),
            hub -> hub.get("vehiclesByState"))
        .containsExactlyInAnyOrder(rows);
  }

  /** BR14 and BR24: the flags of the hub, written as the dashboard would show them. */
  @Then("hub {string} is shown as {}")
  public void hubIsShownAs(String code, String shownAs) {
    boolean[] flags =
        switch (shownAs) {
          case "not flagged" -> new boolean[] {false, false};
          case "nearly empty" -> new boolean[] {true, false};
          case "full" -> new boolean[] {false, true};
          case "nearly empty and full" -> new boolean[] {true, true};
          default -> throw new IllegalArgumentException("Unknown hub status: " + shownAs);
        };
    Map<String, Object> hub = hub(code);

    assertThat(hub.get("nearlyEmpty")).as("nearly empty").isEqualTo(flags[0]);
    assertThat(hub.get("full")).as("full").isEqualTo(flags[1]);
  }

  // ------------------------------------------------------------- open tickets

  @When("the operator opens the open tickets of the dashboard")
  public void theOperatorOpensTheOpenTickets() {
    ResponseEntity<List<Map<String, Object>>> response = operator().getList("/tickets");
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    tickets = response.getBody();
  }

  /** BR19: the order is the API's, nearest SLA deadline first. */
  @Then("the dashboard lists these open tickets, nearest deadline first:")
  public void theDashboardListsTheseOpenTickets(DataTable expected) {
    Tuple[] rows =
        expected.asMaps().stream()
            .map(row ->
                tuple(
                    row.get("vehicle"),
                    row.get("fault"),
                    apiState(row.get("state")),
                    row.get("technician") == null ? "" : row.get("technician"),
                    "yes".equals(row.get("breached"))))
            .toArray(Tuple[]::new);

    assertThat(tickets)
        .allSatisfy(ticket -> assertThat(ticket).containsKey("slaDeadline"))
        .extracting(
            ticket -> vehicleCode(ticket.get("vehicleId")),
            ticket -> ticket.get("faultCode"),
            ticket -> ticket.get("state"),
            ticket -> technicianEmail(ticket.get("technicianId")),
            ticket -> ticket.get("breached"))
        .containsExactly(rows);
  }
}
