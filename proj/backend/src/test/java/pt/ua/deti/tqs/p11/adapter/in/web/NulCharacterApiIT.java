package pt.ua.deti.tqs.p11.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.RestClient;
import pt.ua.deti.tqs.p11.TestcontainersConfiguration;
import pt.ua.deti.tqs.p11.support.ApiClient;
import pt.ua.deti.tqs.p11.support.ApiClient.Registered;

/**
 * KAN-735: a NUL character (U+0000) in any text the client sends is refused at the edge of the API
 * with a 400 on that field, never a 500 from PostgreSQL, and nothing is stored. Found by the ZAP
 * scan (KAN-732) on the login. Covers JSON bodies (login, registration, account creation) and a
 * query parameter (the stay code of a price quote).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class NulCharacterApiIT {

  private static final String NUL_REFUSED = "must not contain the NUL character";

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;

  private RestClient http;
  private Registered tourist;
  private Registered admin;

  @BeforeEach
  void registerATouristAndAnAdmin() {
    jdbc.update("DELETE FROM users");
    http = ApiClient.forPort(port);
    tourist = ApiClient.registerGuest(http, "Ana Sousa", "ana.sousa@example.com", "Passw0rd!");
    admin = ApiClient.registerGuest(http, "Carla Mota", "carla.mota@example.com", "Adm1nPass!");
    // Admin roles are only given in the database (US13); the role is read on every request.
    jdbc.update("UPDATE users SET role = 'ADMIN' WHERE id = ?", admin.id());
  }

  /** The value with a NUL character in the middle, as ZAP sent it ("a\u0000@x.pt"). */
  private static String withNul(String value) {
    return value.substring(0, 2) + "\u0000" + value.substring(2);
  }

  /** A valid body with a NUL character added to one of its fields. */
  private static Map<String, Object> withNulIn(String field, Map<String, Object> valid) {
    Map<String, Object> body = new HashMap<>(valid);
    body.put(field, withNul((String) valid.get(field)));
    return body;
  }

  private ResponseEntity<Map<String, Object>> post(
      String uri, String token, Map<String, Object> body) {
    return http.post()
        .uri(uri)
        .headers(headers -> {
          if (token != null) {
            headers.setBearerAuth(token);
          }
        })
        .contentType(MediaType.APPLICATION_JSON)
        .body(body)
        .retrieve()
        .toEntity(ApiClient.JSON_OBJECT);
  }

  private int accounts() {
    return jdbc.queryForObject("SELECT COUNT(*) FROM users", Integer.class);
  }

  private static void assertNulRefusedOn(
      ResponseEntity<Map<String, Object>> response, String field) {
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getHeaders().getContentType())
        .isNotNull()
        .satisfies(
            type -> assertThat(type.isCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON)).isTrue());
    assertThat(response.getBody())
        .containsEntry("detail", "The request has invalid fields")
        .containsEntry("errors", Map.of(field, NUL_REFUSED));
  }

  @ParameterizedTest
  @ValueSource(strings = {"email", "password"})
  void login_withANulCharacter_returns400OnThatField(String field) {
    Map<String, Object> valid = Map.of("email", "ana.sousa@example.com", "password", "Passw0rd!");

    assertNulRefusedOn(post("/auth/login", null, withNulIn(field, valid)), field);
  }

  @ParameterizedTest
  @ValueSource(strings = {"name", "email", "password"})
  void guestRegistration_withANulCharacter_returns400OnThatFieldAndStoresNothing(String field) {
    Map<String, Object> valid =
        Map.of("name", "Bruno Lima", "email", "bruno.lima@example.com", "password", "Secr3t!xy");
    int before = accounts();

    assertNulRefusedOn(post("/auth/guest", null, withNulIn(field, valid)), field);
    assertThat(accounts()).isEqualTo(before);
  }

  @Test
  void accountCreationByAnAdmin_withANulCharacter_returns400OnThatFieldAndStoresNothing() {
    Map<String, Object> valid =
        Map.of(
            "name", "Duarte Pinto",
            "email", "duarte.pinto@example.com",
            "password", "0perat0r!",
            "role", "OPERATOR");
    int before = accounts();

    assertNulRefusedOn(post("/admin/users", admin.token(), withNulIn("name", valid)), "name");
    assertThat(accounts()).isEqualTo(before);
  }

  @Test
  void priceQuote_withANulCharacterInTheStayCode_returns400OnThatParameter() {
    List<Map<String, Object>> passTypes =
        http.get()
            .uri("/pass-types")
            .headers(headers -> headers.setBearerAuth(tourist.token()))
            .retrieve()
            .body(new ParameterizedTypeReference<>() {});
    assertThat(passTypes).isNotEmpty();
    Object passTypeId = passTypes.getFirst().get("id");

    ResponseEntity<Map<String, Object>> response =
        http.get()
            .uri("/pass-types/{id}/price?stayCode={code}", passTypeId, withNul("STAY2026"))
            .headers(headers -> headers.setBearerAuth(tourist.token()))
            .retrieve()
            .toEntity(ApiClient.JSON_OBJECT);

    assertNulRefusedOn(response, "stayCode");
  }
}
