package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
 * T9 (KAN-2275): the public feed publishes no personal data and nothing that identifies a vehicle,
 * so nobody can follow a ride from it. No file may contain the id or the code of a vehicle, nor the
 * id, name or email of an account; vehicle_status.json, the GBFS file that lists vehicles, is not
 * published at all.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GbfsFeedPrivacyApiIT {

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;

  private RestClient anonymous;

  /** Everything that must not appear in the feed. */
  private final List<String> secrets = new ArrayList<>();

  @BeforeEach
  void startWithAFleetAndAccounts() {
    jdbc.update("DELETE FROM maintenance_tickets");
    jdbc.update("DELETE FROM vehicle_state_changes");
    jdbc.update("DELETE FROM vehicles");
    jdbc.update("DELETE FROM hubs");
    jdbc.update("DELETE FROM users");
    secrets.clear();
    anonymous = ApiClient.forPort(port);
    Registered rui =
        ApiClient.registerGuest(anonymous, "Rui Costa", "rui.costa@example.com", "Passw0rd!");
    jdbc.update("UPDATE users SET role = 'OPERATOR' WHERE id = ?", rui.id());
    Registered ana =
        ApiClient.registerGuest(anonymous, "Ana Lopes", "ana.lopes@example.com", "Passw0rd!");
    secrets.addAll(
        List.of(
            rui.id().toString(),
            "Rui Costa",
            "rui.costa@example.com",
            ana.id().toString(),
            "Ana Lopes",
            "ana.lopes@example.com"));

    FleetApi operator = new FleetApi(anonymous, rui.token());
    UUID hub = operator.hub("hub-03", 10);
    for (String code : List.of("bike-0001", "scooter-0001")) {
      String type = code.startsWith("bike") ? "E_BIKE" : "E_SCOOTER";
      UUID vehicle = FleetApi.id(FleetApi.created(operator.registerVehicle(code, type, hub)));
      operator.transition(vehicle, "ACTIVATE");
      jdbc.update("UPDATE vehicles SET battery_percent = 80 WHERE id = ?", vehicle);
      secrets.add(vehicle.toString());
      secrets.add(code);
    }
  }

  @ParameterizedTest(name = "{0}.json")
  @ValueSource(
      strings = {
        "gbfs",
        "system_information",
        "vehicle_types",
        "station_information",
        "station_status"
      })
  void everyFile_hasNoPersonalDataAndNothingThatIdentifiesAVehicle(String file) {
    ResponseEntity<String> response =
        anonymous.get().uri("/gbfs/v3/" + file + ".json").retrieve().toEntity(String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody())
        .as("%s.json", file)
        .doesNotContain(secrets)
        .doesNotContain("vehicle_id")
        .doesNotContain("vehicle_status");
  }

  @ParameterizedTest(name = "{0}")
  @ValueSource(strings = {"vehicle_status.json", "free_bike_status.json"})
  void filesThatListVehicles_areNotPublished(String file) {
    ResponseEntity<String> response =
        anonymous.get().uri("/gbfs/v3/" + file).retrieve().toEntity(String.class);

    assertThat(response.getStatusCode().is2xxSuccessful()).as("GET %s", file).isFalse();
  }
}
