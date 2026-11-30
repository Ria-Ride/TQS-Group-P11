package pt.ua.deti.tqs.p11.acceptance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import io.cucumber.datatable.DataTable;
import io.cucumber.java.en.Given;
import io.cucumber.java.en.Then;
import io.cucumber.java.en.When;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import pt.ua.deti.tqs.p11.support.ApiClient;
import pt.ua.deti.tqs.p11.support.ShiftableClock;

/**
 * Steps for US07 (KAN-59): the tourist's dashboard, GET /users/me/bookings, run against the real
 * API with the platform clock fixed by ReservationSteps. Times are minutes from that "now".
 *
 * <p>Some changes reach the platform asynchronously (a fault reported over MQTT cancels a
 * reservation, BR18), so every check reads the dashboard again until it holds or 5 seconds pass.
 */
public class DashboardSteps {

  private static final Duration WAIT = Duration.ofSeconds(5);

  @Value("${local.server.port}")
  private int port;

  @Autowired private ShiftableClock clock;
  @Autowired private ReservationSteps reservations;

  private String viewer;

  /** The booking the last "past use" step found, for the steps that follow it. */
  private Map<String, Object> current;

  // ------------------------------------------------------------- helpers

  private Map<String, Object> dashboard() {
    ResponseEntity<Map<String, Object>> response =
        ApiClient.forPort(port)
            .get()
            .uri("/users/me/bookings")
            .header("Authorization", "Bearer " + reservations.freshToken(viewer))
            .retrieve()
            .toEntity(ApiClient.JSON_OBJECT);
    assertThat(response.getStatusCode())
        .as("%s opens the dashboard", viewer)
        .isEqualTo(HttpStatus.OK);
    return response.getBody();
  }

  /** Reads the dashboard again until the check holds, or fails with its last error. */
  private void eventually(Consumer<Map<String, Object>> check) {
    await().atMost(WAIT).untilAsserted(() -> check.accept(dashboard()));
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> ongoing(Map<String, Object> dashboard) {
    return (List<Map<String, Object>>) dashboard.get("ongoing");
  }

  @SuppressWarnings("unchecked")
  private static Map<String, Object> past(Map<String, Object> dashboard) {
    return (Map<String, Object>) dashboard.get("past");
  }

  @SuppressWarnings("unchecked")
  private static List<Map<String, Object>> pastUses(Map<String, Object> dashboard) {
    return (List<Map<String, Object>>) past(dashboard).get("items");
  }

  private static List<Map<String, Object>> inState(
      List<Map<String, Object>> bookings, String state) {
    return bookings.stream().filter(booking -> state.equals(booking.get("state"))).toList();
  }

  @SuppressWarnings("unchecked")
  private static Object nested(Map<String, Object> booking, String object, String field) {
    return ((Map<String, Object>) booking.get(object)).get(field);
  }

  private Instant minute(long minutes) {
    return reservations.now().plus(Duration.ofMinutes(minutes));
  }

  private static Instant instant(Map<String, Object> booking, String field) {
    return Instant.parse((String) booking.get(field));
  }

  // ------------------------------------------------------------- Given / When

  @Given("{int} minutes have passed")
  public void minutesHavePassed(int minutes) {
    clock.fixAt(minute(minutes));
  }

  @When("{string} opens the dashboard")
  public void opensTheDashboard(String name) {
    viewer = name;
    dashboard();
  }

  // ------------------------------------------------------------- ongoing

  @Then("the active ride is {string} of type {string} from hub {string}")
  public void theActiveRideIs(String vehicle, String type, String hub) {
    eventually(
        dashboard -> {
          List<Map<String, Object>> active = inState(ongoing(dashboard), "ACTIVE");
          assertThat(active).hasSize(1);
          current = active.getFirst();
          assertThat(nested(current, "vehicle", "code")).isEqualTo(vehicle);
          assertThat(nested(current, "vehicle", "type")).isEqualTo(type);
          assertThat(nested(current, "startHub", "code")).isEqualTo(hub);
        });
  }

  @Then("its elapsed time is {int} minutes")
  public void itsElapsedTimeIs(int minutes) {
    assertThat(((Number) current.get("elapsedSeconds")).longValue()).isEqualTo(minutes * 60L);
  }

  @Then("there is no active ride")
  public void thereIsNoActiveRide() {
    eventually(dashboard -> assertThat(inState(ongoing(dashboard), "ACTIVE")).isEmpty());
  }

  @Then("the upcoming booking is {string} at hub {string} from minute {int} to minute {int}")
  public void theUpcomingBookingIs(String vehicle, String hub, int from, int to) {
    eventually(
        dashboard -> {
          List<Map<String, Object>> reserved = inState(ongoing(dashboard), "RESERVED");
          assertThat(reserved).hasSize(1);
          Map<String, Object> booking = reserved.getFirst();
          assertThat(nested(booking, "vehicle", "code")).isEqualTo(vehicle);
          assertThat(nested(booking, "startHub", "code")).isEqualTo(hub);
          assertThat(instant(booking, "plannedStart")).isEqualTo(minute(from));
          assertThat(instant(booking, "plannedEnd")).isEqualTo(minute(to));
        });
  }

  @Then("there is no upcoming booking")
  public void thereIsNoUpcomingBooking() {
    eventually(dashboard -> assertThat(inState(ongoing(dashboard), "RESERVED")).isEmpty());
  }

  // ------------------------------------------------------------- past

  @Then("there are no past uses")
  public void thereAreNoPastUses() {
    eventually(
        dashboard -> {
          assertThat(pastUses(dashboard)).isEmpty();
          assertThat(past(dashboard)).containsEntry("totalItems", 0);
        });
  }

  @Then("the past use is {string} from hub {string} to hub {string}")
  public void thePastUseIs(String vehicle, String startHub, String endHub) {
    eventually(
        dashboard -> {
          List<Map<String, Object>> completed = inState(pastUses(dashboard), "COMPLETED");
          assertThat(completed).hasSize(1);
          current = completed.getFirst();
          assertThat(nested(current, "vehicle", "code")).isEqualTo(vehicle);
          assertThat(nested(current, "startHub", "code")).isEqualTo(startHub);
          assertThat(nested(current, "endHub", "code")).isEqualTo(endHub);
        });
  }

  @Then("it ran from minute {int} to minute {int}")
  public void itRanFromMinuteTo(int from, int to) {
    assertThat(instant(current, "startedAt")).isEqualTo(minute(from));
    assertThat(instant(current, "endedAt")).isEqualTo(minute(to));
  }

  /** BR12, BR13: the breakdown as the dashboard shows it, from the payments table. */
  @Then("its charges are:")
  public void itsChargesAre(DataTable table) {
    Map<String, String> expected = table.asMaps().getFirst();
    assertThat(nested(current, "deposit", "amount")).isEqualTo(expected.get("deposit"));
    assertThat(((Number) current.get("lateMinutes")).longValue())
        .isEqualTo(Long.parseLong(expected.get("late minutes")));
    assertThat(current.get("overtimeCharge")).isEqualTo(expected.get("overtime"));
    assertThat(nested(current, "deposit", "captured")).isEqualTo(expected.get("captured"));
    assertThat(nested(current, "deposit", "released")).isEqualTo(expected.get("released"));
    assertThat(current.get("total")).isEqualTo(expected.get("total"));
  }

  @Then("the past use of {string} at hub {string} is {string} with reason {string}")
  public void thePastUseIsWithReason(String vehicle, String hub, String state, String reason) {
    eventually(
        dashboard -> {
          List<Map<String, Object>> found = inState(pastUses(dashboard), state);
          assertThat(found).hasSize(1);
          current = found.getFirst();
          assertThat(nested(current, "vehicle", "code")).isEqualTo(vehicle);
          assertThat(nested(current, "startHub", "code")).isEqualTo(hub);
          assertThat(current.get("cancelReason")).isEqualTo(reason);
        });
  }

  @Then("its planned period was from minute {int} to minute {int}")
  public void itsPlannedPeriodWas(int from, int to) {
    assertThat(instant(current, "plannedStart")).isEqualTo(minute(from));
    assertThat(instant(current, "plannedEnd")).isEqualTo(minute(to));
  }

  /** BR13, BR18: the deposit is given back whole and the use cost nothing. */
  @Then("its deposit of {bigdecimal} EUR was released in full and nothing was charged")
  public void itsDepositWasReleasedInFull(BigDecimal deposit) {
    String amount = deposit.setScale(2).toPlainString();
    assertThat(nested(current, "deposit", "status")).isEqualTo("RELEASED");
    assertThat(nested(current, "deposit", "amount")).isEqualTo(amount);
    assertThat(nested(current, "deposit", "released")).isEqualTo(amount);
    assertThat(nested(current, "deposit", "captured")).isEqualTo("0.00");
    assertThat(current.get("total")).isEqualTo("0.00");
  }
}