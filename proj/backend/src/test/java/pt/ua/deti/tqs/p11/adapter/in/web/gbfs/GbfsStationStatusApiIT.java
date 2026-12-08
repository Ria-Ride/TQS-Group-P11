package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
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
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * T9 (KAN-2275), acceptance criterion: the station status of a hub matches the US02 vehicle search
 * for the same hub. For every hub, the vehicles available (in total and per type) are the ones the
 * search marks bookable, and the docks available are the capacity minus every vehicle the search
 * lists. Checked again after the fleet changes, so the feed follows the state and is not a copy.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GbfsStationStatusApiIT {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  /** The US02 types and their ids in the feed (vehicle_types.json). */
  private static final Map<String, String> FEED_TYPE_IDS =
      Map.of("E_BIKE", "e_bike", "E_SCOOTER", "e_scooter");

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;

  private RestClient anonymous;
  private FleetApi operator;
  private FleetApi tourist;
  private UUID central;
  private UUID station;

  @BeforeEach
  void startWithAFleetOfEveryKindOfVehicle() {
    jdbc.update("DELETE FROM maintenance_tickets");
    jdbc.update("DELETE FROM vehicle_state_changes");
    jdbc.update("DELETE FROM vehicles");
    jdbc.update("DELETE FROM hubs");
    jdbc.update("DELETE FROM users");
    anonymous = ApiClient.forPort(port);
    Registered rui =
        ApiClient.registerGuest(anonymous, "Rui Costa", "rui.costa@example.com", "Passw0rd!");
    jdbc.update("UPDATE users SET role = 'OPERATOR' WHERE id = ?", rui.id());
    operator = new FleetApi(anonymous, rui.token());
    Registered ana =
        ApiClient.registerGuest(anonymous, "Ana Lopes", "ana.lopes@example.com", "Passw0rd!");
    tourist = new FleetApi(anonymous, ana.token());

    central = operator.hub("hub-03", 10);
    station = operator.hub("hub-05", 3);
    available("bike-0001", "E_BIKE", central, 80);
    available("bike-0002", "E_BIKE", central, 15);
    available("bike-0003", "E_BIKE", central, null);
    available("scooter-0001", "E_SCOOTER", central, 90);
    UUID reserved = available("scooter-0002", "E_SCOOTER", central, 90);
    jdbc.update("UPDATE vehicles SET state = 'RESERVED' WHERE id = ?", reserved);
    UUID broken = available("bike-0004", "E_BIKE", central, 70);
    jdbc.update("UPDATE vehicles SET state = 'MAINTENANCE' WHERE id = ?", broken);
    FleetApi.created(operator.registerVehicle("bike-0005", "E_BIKE", central));
    available("bike-0006", "E_BIKE", station, 60);
    available("scooter-0003", "E_SCOOTER", station, 60);
    available("scooter-0004", "E_SCOOTER", station, 5);
  }

  /** An Available vehicle at the hub; the battery is written as a telemetry update would. */
  private UUID available(String code, String type, UUID hub, Integer battery) {
    UUID id = FleetApi.id(FleetApi.created(operator.registerVehicle(code, type, hub)));
    assertThat(operator.transition(id, "ACTIVATE").getStatusCode())
        .as("setup: activate %s", code)
        .isEqualTo(HttpStatus.OK);
    setBattery(id, battery);
    return id;
  }

  private void setBattery(UUID vehicle, Integer percent) {
    jdbc.update("UPDATE vehicles SET battery_percent = ? WHERE id = ?", percent, vehicle);
  }

  /** The station of the hub with that code in station_status.json, fetched without a token. */
  private JsonNode stationStatus(String hubCode) {
    ResponseEntity<String> response =
        anonymous.get().uri("/gbfs/v3/station_status.json").retrieve().toEntity(String.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    for (JsonNode node : JSON.readTree(response.getBody()).path("data").path("stations")) {
      if (hubCode.equals(node.path("station_id").asString())) {
        return node;
      }
    }
    throw new AssertionError("No station " + hubCode + " in " + response.getBody());
  }

  /** The US02 search as a tourist sees it. */
  private List<Map<String, Object>> search(UUID hub) {
    ResponseEntity<List<Map<String, Object>>> response =
        tourist.getList("/hubs/" + hub + "/vehicles");
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    return response.getBody();
  }

  private int capacityOf(UUID hub) {
    return (Integer) operator.get("/hubs/" + hub).getBody().get("capacity");
  }

  private void assertStatusMatchesSearch(UUID hub, String hubCode) {
    List<Map<String, Object>> found = search(hub);
    Map<String, Integer> bookableByFeedType = new HashMap<>();
    FEED_TYPE_IDS.values().forEach(feedType -> bookableByFeedType.put(feedType, 0));
    for (Map<String, Object> vehicle : found) {
      if (Boolean.TRUE.equals(vehicle.get("bookable"))) {
        bookableByFeedType.merge(FEED_TYPE_IDS.get((String) vehicle.get("type")), 1, Integer::sum);
      }
    }
    int bookable = bookableByFeedType.values().stream().mapToInt(Integer::intValue).sum();

    JsonNode status = stationStatus(hubCode);

    assertThat(status.path("num_vehicles_available").asInt())
        .as("%s: vehicles available = vehicles the search marks bookable", hubCode)
        .isEqualTo(bookable);
    Map<String, Integer> feedByType = new HashMap<>();
    for (JsonNode count : status.path("vehicle_types_available")) {
      feedByType.put(count.path("vehicle_type_id").asString(), count.path("count").asInt());
    }
    assertThat(feedByType)
        .as("%s: available per type = bookable per type in the search", hubCode)
        .isEqualTo(bookableByFeedType);
    assertThat(status.path("num_docks_available").asInt())
        .as("%s: docks available = capacity - vehicles the search lists", hubCode)
        .isEqualTo(capacityOf(hub) - found.size());
  }

  @Test
  void stationStatus_matchesTheVehicleSearchOfEveryHub() {
    assertStatusMatchesSearch(central, "hub-03");
    assertStatusMatchesSearch(station, "hub-05");
  }

  /** The feed is made from the current state, not cached: a change shows in both at once. */
  @Test
  void stationStatus_afterTheFleetChanges_stillMatchesTheVehicleSearch() {
    List<Map<String, Object>> before = search(station);
    UUID scooter =
        before.stream()
            .filter(vehicle -> "scooter-0004".equals(vehicle.get("code")))
            .map(vehicle -> UUID.fromString((String) vehicle.get("id")))
            .findFirst()
            .orElseThrow();

    setBattery(scooter, 95);

    assertStatusMatchesSearch(station, "hub-05");
    assertThat(stationStatus("hub-05").path("num_vehicles_available").asInt()).isEqualTo(3);
  }

  /** BR14: a full hub refuses the end of a ride, so the feed says it does not take returns. */
  @Test
  void stationStatus_fullHub_isNotReturning() {
    assertThat(stationStatus("hub-05").path("is_returning").asBoolean()).isFalse();
    assertThat(stationStatus("hub-03").path("is_returning").asBoolean()).isTrue();
    assertStatusMatchesSearch(station, "hub-05");
  }
}
