package pt.ua.deti.tqs.p11.adapter.in.web.gbfs;

import static org.assertj.core.api.Assertions.assertThat;

import com.networknt.schema.InputFormat;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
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
 * T9 (KAN-2275): every file of the public GBFS v3.0 feed, fetched without a token, conforms to the
 * official JSON schema of the same name (src/test/resources/gbfs/v3.0, copied unchanged from
 * MobilityData). Formats such as date-time and email are asserted too, not only the structure.
 *
 * <p>The fleet has a vehicle a tourist can book and vehicles they cannot (low battery, no reading
 * yet, reserved, in maintenance, deactivated), both vehicle types and an empty hub, so the feed is
 * checked with every kind of value it can publish. What the values mean is tested elsewhere: the
 * mapping in its unit tests, and the station status against the US02 search in its own API test.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class GbfsFeedContractApiIT {

  private static final String FEED = "/gbfs/v3/";
  private static final String SCHEMAS = "classpath:gbfs/v3.0/";

  /** Every file the feed publishes besides the discovery file, gbfs.json. */
  private static final List<String> LINKED_FILES =
      List.of("system_information", "vehicle_types", "station_information", "station_status");

  /** The GBFS v3.0 schemas declare draft-07. */
  private static final SchemaRegistry SCHEMA_REGISTRY =
      SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_7);

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;

  private RestClient anonymous;
  private FleetApi operator;

  @BeforeEach
  void startWithARepresentativeFleet() {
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

    UUID central =
        FleetApi.id(
            FleetApi.created(operator.registerHub("hub-03", "Ria Central", 40.6405, -8.6538, 10)));
    FleetApi.created(operator.registerHub("hub-05", "Ria Station", 40.6436, -8.6410, 4));

    available("bike-0001", "E_BIKE", central, 80);
    available("scooter-0001", "E_SCOOTER", central, 10);
    available("bike-0002", "E_BIKE", central, null);
    UUID reserved = available("bike-0003", "E_BIKE", central, 90);
    jdbc.update("UPDATE vehicles SET state = 'RESERVED' WHERE id = ?", reserved);
    UUID broken = available("scooter-0002", "E_SCOOTER", central, 70);
    jdbc.update("UPDATE vehicles SET state = 'MAINTENANCE' WHERE id = ?", broken);
    FleetApi.created(operator.registerVehicle("bike-0004", "E_BIKE", central));
  }

  /** An Available vehicle at the hub; the battery is written as a telemetry update would. */
  private UUID available(String code, String type, UUID hub, Integer battery) {
    UUID id = FleetApi.id(FleetApi.created(operator.registerVehicle(code, type, hub)));
    assertThat(operator.transition(id, "ACTIVATE").getStatusCode())
        .as("setup: activate %s", code)
        .isEqualTo(HttpStatus.OK);
    jdbc.update("UPDATE vehicles SET battery_percent = ? WHERE id = ?", battery, id);
    return id;
  }

  /** A GET with no token, as a trip planner fetches the feed. */
  private ResponseEntity<String> fetch(String uri) {
    return anonymous.get().uri(uri).retrieve().toEntity(String.class);
  }

  private static List<String> schemaErrors(String file, String body) {
    Schema schema = SCHEMA_REGISTRY.getSchema(SchemaLocation.of(SCHEMAS + file + ".json"));
    schema.initializeValidators();
    return schema
        .validate(
            body,
            InputFormat.JSON,
            context -> context.executionConfig(config -> config.formatAssertionsEnabled(true)))
        .stream()
        .map(Object::toString)
        .toList();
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
  void everyFile_isPublicJsonThatConformsToItsOfficialSchema(String file) {
    ResponseEntity<String> response = fetch(FEED + file + ".json");

    assertThat(response.getStatusCode())
        .as("GET %s.json without a token", file)
        .isEqualTo(HttpStatus.OK);
    assertThat(response.getHeaders().getContentType())
        .as("content type of %s.json", file)
        .isNotNull()
        .matches(type -> type.isCompatibleWith(MediaType.APPLICATION_JSON));
    assertThat(schemaErrors(file, response.getBody()))
        .as("%s.json against the official GBFS v3.0 schema", file)
        .isEmpty();
  }

  /** Trip planners only know the discovery URL: every other file must be reachable from it. */
  @Test
  void discovery_linksEveryOtherFileWithAnAbsoluteUrlThatAnswers() {
    JsonNode feeds = JSON.readTree(fetch(FEED + "gbfs.json").getBody()).path("data").path("feeds");

    List<String> names = new ArrayList<>();
    for (JsonNode feed : feeds) {
      String name = feed.path("name").asString();
      String url = feed.path("url").asString();
      names.add(name);
      assertThat(url)
          .as("URL of %s", name)
          .isEqualTo("http://localhost:" + port + FEED + name + ".json");
      assertThat(fetch(url).getStatusCode()).as("GET %s", url).isEqualTo(HttpStatus.OK);
    }
    assertThat(names).containsAll(LINKED_FILES);
  }
}
