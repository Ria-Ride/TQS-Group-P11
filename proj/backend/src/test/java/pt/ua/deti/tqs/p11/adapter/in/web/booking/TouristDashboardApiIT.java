package pt.ua.deti.tqs.p11.adapter.in.web.booking;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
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
 * GET /users/me/bookings (US07) over HTTP with a real database. The bookings and their deposits are
 * written straight to the tables, as the earlier stories leave them, so each state of the dashboard
 * is set up exactly. The rules are tested in the use case and domain tests; here the JSON, the
 * paging parameters and that a tourist only ever gets their own bookings (BR23). The clock is the
 * real one, so the elapsed time is checked within a margin; the exact value is in the Gherkin.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(TestcontainersConfiguration.class)
class TouristDashboardApiIT {

  private static final UUID DAY_ID = UUID.fromString("7a1e0000-0000-4000-8000-000000000001");
  private static final String EMAILS = "'%.dashboardapi@example.com'";
  private static final String CODES = "'dash-%'";

  @Value("${local.server.port}")
  private int port;

  @Autowired private JdbcTemplate jdbc;

  private RestClient http;
  private Registered ana;
  private UUID pass;
  private UUID hub03;
  private UUID hub05;
  private UUID bike;
  private Instant now;

  /** Before and after each test; children first, so no row points to this test's rows. */
  @AfterEach
  void removeTheRowsOfThisTest() {
    String mine = "(SELECT id FROM users WHERE email LIKE " + EMAILS + ")";
    jdbc.update("DELETE FROM payments WHERE account_id IN " + mine);
    jdbc.update("DELETE FROM bookings WHERE account_id IN " + mine);
    jdbc.update("DELETE FROM passes WHERE account_id IN " + mine);
    jdbc.update("DELETE FROM vehicles WHERE code LIKE " + CODES);
    jdbc.update("DELETE FROM hubs WHERE code LIKE " + CODES);
    jdbc.update("DELETE FROM users WHERE email LIKE " + EMAILS);
  }

  @BeforeEach
  void aTouristWithAPassAndABikeBetweenTwoHubs() {
    removeTheRowsOfThisTest();
    now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    http = ApiClient.forPort(port);
    ana = ApiClient.registerGuest(http, "Ana Tester", "ana.dashboardapi@example.com", "Passw0rd!");
    pass = insertPass(ana.id());
    hub03 = insertHub("dash-hub-03", "Canal Central");
    hub05 = insertHub("dash-hub-05", "Hotel Ria Azul");
    bike = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO vehicles (id, code, type, state, hub_id) VALUES (?, 'dash-bike-1', 'E_BIKE',"
            + " 'IN_USE', NULL)",
        bike);
  }

  // ------------------------------------------------------------- rows, as the stories leave them

  private UUID insertPass(UUID account) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO passes (id, account_id, pass_type_id, price, valid_from, valid_to)"
            + " VALUES (?, ?, ?, 10.00, ?, ?)",
        id,
        account,
        DAY_ID,
        Timestamp.from(now.minus(Duration.ofDays(1))),
        Timestamp.from(now.plus(Duration.ofDays(1))));
    return id;
  }

  private UUID insertHub(String code, String name) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO hubs (id, code, name, latitude, longitude, capacity)"
            + " VALUES (?, ?, ?, 40.6405, -8.6538, 10)",
        id,
        code,
        name);
    return id;
  }

  /**
   * A booking with the rules of the booking tests: 30.00 deposit, 10 min grace, 2.00 per 15 min.
   */
  private UUID insertBooking(
      UUID account,
      String state,
      Instant plannedStart,
      Instant plannedEnd,
      Instant startedAt,
      Instant endedAt,
      UUID endHub,
      String cancelReason) {
    UUID id = UUID.randomUUID();
    jdbc.update(
        "INSERT INTO bookings (id, account_id, vehicle_id, pass_id, start_hub_id, planned_start,"
            + " planned_end, deposit_reference, deposit_amount, start_window_seconds,"
            + " repositioning_window_seconds, overtime_grace_seconds, overtime_block_seconds,"
            + " overtime_price_per_block, state, started_at, ended_at, end_hub_id, cancel_reason)"
            + " VALUES (?, ?, ?, ?, ?, ?, ?, 'au', 30.00, 900, 900, 600, 900, 2.00, ?, ?, ?, ?, ?)",
        id,
        account,
        bike,
        account.equals(ana.id()) ? pass : insertPass(account),
        hub03,
        Timestamp.from(plannedStart),
        Timestamp.from(plannedEnd),
        state,
        startedAt == null ? null : Timestamp.from(startedAt),
        endedAt == null ? null : Timestamp.from(endedAt),
        endHub,
        cancelReason);
    return id;
  }

  /** The deposit of a booking, in the state the payments table keeps it. */
  private void insertDeposit(UUID account, UUID booking, String state, String captured) {
    jdbc.update(
        "INSERT INTO payments (id, account_id, kind, booking_id, amount, state, gateway_reference,"
            + " created_at, captured_amount)"
            + " VALUES (?, ?, 'DEPOSIT', ?, 30.00, ?, 'au', ?, CAST(? AS NUMERIC))",
        UUID.randomUUID(),
        account,
        booking,
        state,
        Timestamp.from(now),
        captured);
  }

  /** Ana's ride of 5 minutes planned, started an hour ago and ended at hub-05 26 minutes late. */
  private UUID completedRide() {
    Instant start = now.minus(Duration.ofHours(1));
    UUID id =
        insertBooking(
            ana.id(),
            "COMPLETED",
            start,
            start.plus(Duration.ofMinutes(5)),
            start,
            start.plus(Duration.ofMinutes(31)),
            hub05,
            null);
    insertDeposit(ana.id(), id, "CAPTURED", "4.00");
    return id;
  }

  /** Ana's reservation for later, cancelled by a fault of its vehicle (BR18). */
  private UUID cancelledByAFault(Instant plannedStart) {
    UUID id =
        insertBooking(
            ana.id(),
            "CANCELLED",
            plannedStart,
            plannedStart.plus(Duration.ofHours(1)),
            null,
            null,
            null,
            "VEHICLE_FAULT");
    insertDeposit(ana.id(), id, "RELEASED", null);
    return id;
  }

  private ResponseEntity<Map<String, Object>> dashboard(String token, String query) {
    return http.get()
        .uri("/users/me/bookings" + query)
        .header("Authorization", "Bearer " + token)
        .retrieve()
        .toEntity(ApiClient.JSON_OBJECT);
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> ongoing(ResponseEntity<Map<String, Object>> response) {
    return (List<Map<String, Object>>) response.getBody().get("ongoing");
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> past(ResponseEntity<Map<String, Object>> response) {
    return (Map<String, Object>) response.getBody().get("past");
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> pastItems(ResponseEntity<Map<String, Object>> response) {
    return (List<Map<String, Object>>) past(response).get("items");
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> field(Map<String, Object> booking, String name) {
    return (Map<String, Object>) booking.get(name);
  }

  // ------------------------------------------------------------- the dashboard

  /** US07: vehicle, start hub and elapsed time of the active ride; real clock, so a margin. */
  @Test
  void activeRide_isOngoingWithItsVehicleStartHubAndElapsedTime() {
    Instant started = now.minus(Duration.ofMinutes(12));
    UUID riding =
        insertBooking(
            ana.id(),
            "ACTIVE",
            started,
            started.plus(Duration.ofMinutes(30)),
            started,
            null,
            null,
            null);
    insertDeposit(ana.id(), riding, "AUTHORIZED", null);

    ResponseEntity<Map<String, Object>> response = dashboard(ana.token(), "");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(ongoing(response)).hasSize(1);
    Map<String, Object> active = ongoing(response).getFirst();
    assertThat(active)
        .containsEntry("id", riding.toString())
        .containsEntry("state", "ACTIVE")
        .containsEntry("endHub", null);
    assertThat(field(active, "vehicle"))
        .containsEntry("code", "dash-bike-1")
        .containsEntry("type", "E_BIKE");
    assertThat(field(active, "startHub"))
        .containsEntry("code", "dash-hub-03")
        .containsEntry("name", "Canal Central");
    assertThat(((Number) active.get("elapsedSeconds")).longValue()).isBetween(720L, 780L);
    assertThat(field(active, "deposit")).containsEntry("status", "HELD");
    assertThat(pastItems(response)).isEmpty();
  }

  /** BR12, BR13 as in US06, from what the payments table recorded. */
  @Test
  void pastRide_hasItsPeriodHubsDepositOvertimeAndTotal() {
    completedRide();

    Map<String, Object> ride = pastItems(dashboard(ana.token(), "")).getFirst();

    assertThat(ride)
        .containsEntry("state", "COMPLETED")
        .containsEntry("lateMinutes", 26)
        .containsEntry("overtimeCharge", "4.00")
        .containsEntry("total", "4.00")
        .containsEntry("currency", "EUR");
    assertThat(Instant.parse((String) ride.get("startedAt")))
        .isEqualTo(now.minus(Duration.ofHours(1)));
    assertThat(Instant.parse((String) ride.get("endedAt")))
        .isEqualTo(now.minus(Duration.ofHours(1)).plus(Duration.ofMinutes(31)));
    assertThat(field(ride, "startHub")).containsEntry("code", "dash-hub-03");
    assertThat(field(ride, "endHub")).containsEntry("code", "dash-hub-05");
    assertThat(field(ride, "deposit"))
        .containsEntry("status", "CAPTURED")
        .containsEntry("amount", "30.00")
        .containsEntry("captured", "4.00")
        .containsEntry("released", "26.00");
  }

  /** BR18: the reason as a code, and the whole deposit given back. */
  @Test
  void bookingCancelledByAFault_hasTheReasonAndTheReleasedDeposit() {
    cancelledByAFault(now.minus(Duration.ofHours(2)));

    Map<String, Object> cancelled = pastItems(dashboard(ana.token(), "")).getFirst();

    assertThat(cancelled)
        .containsEntry("state", "CANCELLED")
        .containsEntry("cancelReason", "VEHICLE_FAULT")
        .containsEntry("total", "0.00");
    assertThat(field(cancelled, "deposit"))
        .containsEntry("status", "RELEASED")
        .containsEntry("captured", "0.00")
        .containsEntry("released", "30.00");
  }

  // ------------------------------------------------------------- pages

  @Test
  void pastUses_areLatestFirstInPagesOfTheAskedSize() {
    UUID older = cancelledByAFault(now.minus(Duration.ofHours(3)));
    UUID ride = completedRide();
    UUID newer = cancelledByAFault(now.minus(Duration.ofMinutes(30)));

    ResponseEntity<Map<String, Object>> first = dashboard(ana.token(), "?page=0&size=2");
    ResponseEntity<Map<String, Object>> second = dashboard(ana.token(), "?page=1&size=2");

    assertThat(pastItems(first))
        .extracting(booking -> booking.get("id"))
        .containsExactly(newer.toString(), ride.toString());
    assertThat(past(first))
        .containsEntry("page", 0)
        .containsEntry("size", 2)
        .containsEntry("totalItems", 3)
        .containsEntry("totalPages", 2);
    assertThat(pastItems(second))
        .extracting(booking -> booking.get("id"))
        .containsExactly(older.toString());
  }

  @Test
  void withoutPagingParameters_isTheFirstPageOfTen() {
    assertThat(past(dashboard(ana.token(), "")))
        .containsEntry("page", 0)
        .containsEntry("size", 10)
        .containsEntry("totalItems", 0)
        .containsEntry("totalPages", 0);
  }

  @Test
  void negativePage_is400OnPage() {
    ResponseEntity<Map<String, Object>> response = dashboard(ana.token(), "?page=-1");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(FleetApi.errors(response)).containsEntry("page", "must be 0 or more");
  }

  /** Between 1 and 50 bookings a page, so one request never reads the whole history. */
  @Test
  void sizeOutOfRange_is400OnSize() {
    for (String size : List.of("0", "51")) {
      ResponseEntity<Map<String, Object>> response = dashboard(ana.token(), "?size=" + size);

      assertThat(response.getStatusCode()).as("size %s", size).isEqualTo(HttpStatus.BAD_REQUEST);
      assertThat(FleetApi.errors(response)).containsEntry("size", "must be from 1 to 50");
    }
  }

  // ------------------------------------------------------------- own data only (BR23)

  @Test
  void anotherTourist_seesOnlyTheirOwnBookings() {
    completedRide();
    Registered bruno =
        ApiClient.registerGuest(
            http, "Bruno Tester", "bruno.dashboardapi@example.com", "Passw0rd!");

    ResponseEntity<Map<String, Object>> response = dashboard(bruno.token(), "");

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(ongoing(response)).isEmpty();
    assertThat(pastItems(response)).isEmpty();
    assertThat(past(response)).containsEntry("totalItems", 0);
  }
}
