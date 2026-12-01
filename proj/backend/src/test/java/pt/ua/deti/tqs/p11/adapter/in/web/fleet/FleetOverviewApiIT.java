package pt.ua.deti.tqs.p11.adapter.in.web.fleet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.support.ApiClient;
import pt.ua.deti.tqs.p11.support.ApiClient.Registered;
import pt.ua.deti.tqs.p11.support.FleetApi;

/**
 * US12 (KAN-741): the fleet status of the operator dashboard through GET /fleet/overview, as an
 * operator. The counting and the flags are tested in FleetOverviewUseCaseTest and HubTest; here,
 * the JSON the dashboard reads. Who may call it is in AccessMatrixApiIT.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class FleetOverviewApiIT {

  /** The vehicle lifecycle order (Product Specs 3.3), which the JSON keeps. */
  private static final List<String> ALL_STATES =
      List.of(
          "DEACTIVATED", "AVAILABLE", "RESERVED", "IN_USE", "MAINTENANCE", "IN_TRANSIT", "RETIRED");

  private static final List<String> STATES_AT_A_HUB =
      List.of("DEACTIVATED", "AVAILABLE", "RESERVED", "MAINTENANCE");

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;

  private FleetApi operator;

  /** Roles are set in the database and read on every request, so the token works right away. */
  @BeforeEach
  void loginAsOperatorWithAnEmptyFleet() {
    jdbc.update("DELETE FROM maintenance_tickets");
    jdbc.update("DELETE FROM vehicle_state_changes");
    jdbc.update("DELETE FROM vehicles");
    jdbc.update("DELETE FROM hubs");
    jdbc.update("DELETE FROM users");
    RestClient http = ApiClient.forPort(port);
    Registered rui =
        ApiClient.registerGuest(http, "Rui Costa", "rui.costa@example.com", "Passw0rd!");
    jdbc.update("UPDATE users SET role = 'OPERATOR' WHERE id = ?", rui.id());
    operator = new FleetApi(http, rui.token());
  }

  private UUID available(String code, UUID hub) {
    UUID vehicle = operator.bike(code, hub);
    assertThat(operator.transition(vehicle, "ACTIVATE").getStatusCode())
        .as("setup: activate %s", code)
        .isEqualTo(HttpStatus.OK);
    return vehicle;
  }

  private ResponseEntity<Map<String, Object>> overview() {
    return operator.get("/fleet/overview");
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> mapOf(Object json) {
    return (Map<String, Object>) json;
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> hubsOf(ResponseEntity<Map<String, Object>> response) {
    return (List<Map<String, Object>>) response.getBody().get("hubs");
  }

  @Test
  void overview_givesTheVehiclesPerStateAcrossTheFleet_inLifecycleOrder() {
    UUID hub01 = operator.hub("hub-01", 10);
    available("bike-0001", hub01);
    available("bike-0002", hub01);
    operator.bike("bike-0003", hub01);
    UUID retired = operator.bike("bike-0004", hub01);
    assertThat(operator.transition(retired, "RETIRE").getStatusCode())
        .as("setup: retire")
        .isEqualTo(HttpStatus.OK);

    ResponseEntity<Map<String, Object>> response = overview();

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    Map<String, Object> byState = mapOf(response.getBody().get("vehiclesByState"));
    assertThat(byState.keySet()).containsExactlyElementsOf(ALL_STATES);
    assertThat(byState)
        .containsEntry("DEACTIVATED", 1)
        .containsEntry("AVAILABLE", 2)
        .containsEntry("RESERVED", 0)
        .containsEntry("IN_USE", 0)
        .containsEntry("MAINTENANCE", 0)
        .containsEntry("IN_TRANSIT", 0)
        .containsEntry("RETIRED", 1);
  }

  @Test
  void overview_givesEachHubByCodeWithItsVehiclesPerStateAndFlags() {
    UUID hub02 = operator.hub("hub-02", 2);
    UUID hub01 = operator.hub("hub-01", 10);
    available("bike-0001", hub01);
    available("bike-0002", hub01);
    operator.bike("bike-0003", hub01);
    available("bike-0004", hub02);
    UUID broken = available("bike-0005", hub02);
    // No API sends a vehicle to Maintenance without a fault reading (US10), as in FleetSteps.
    jdbc.update("UPDATE vehicles SET state = 'MAINTENANCE' WHERE id = ?", broken);

    List<Map<String, Object>> hubs = hubsOf(overview());

    // hub-01: 2 Available of 10 is nearly empty (BR24), 3 held of 10 is not full (BR14).
    // hub-02: 1 Available of 2 is not nearly empty, 2 held of 2 is full.
    assertThat(hubs)
        .extracting(
            hub -> hub.get("code"),
            hub -> hub.get("capacity"),
            hub -> hub.get("vehiclesHeld"),
            hub -> hub.get("nearlyEmpty"),
            hub -> hub.get("full"))
        .containsExactly(tuple("hub-01", 10, 3, true, false), tuple("hub-02", 2, 2, false, true));
    assertThat(hubs.get(0)).containsKeys("id", "name");
    Map<String, Object> hub01States = mapOf(hubs.get(0).get("vehiclesByState"));
    assertThat(hub01States.keySet()).containsExactlyElementsOf(STATES_AT_A_HUB);
    assertThat(hub01States)
        .containsEntry("DEACTIVATED", 1)
        .containsEntry("AVAILABLE", 2)
        .containsEntry("RESERVED", 0)
        .containsEntry("MAINTENANCE", 0);
    assertThat(mapOf(hubs.get(1).get("vehiclesByState")))
        .containsEntry("AVAILABLE", 1)
        .containsEntry("MAINTENANCE", 1);
  }

  @Test
  void overview_emptyFleet_givesZeroForEveryStateAndNoHubs() {
    ResponseEntity<Map<String, Object>> response = overview();

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(mapOf(response.getBody().get("vehiclesByState")))
        .containsOnlyKeys(ALL_STATES)
        .allSatisfy((state, count) -> assertThat(count).isEqualTo(0));
    assertThat(hubsOf(response)).isEmpty();
  }
}
