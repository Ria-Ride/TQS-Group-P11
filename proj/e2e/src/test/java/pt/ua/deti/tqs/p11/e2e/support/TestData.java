package pt.ua.deti.tqs.p11.e2e.support;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Prepares, through the API, what a journey needs before its first UI step: accounts, hubs,
 * vehicles, tickets and stay codes. A journey only clicks through the part it tests.
 *
 * <p>Every code and email is unique to the run, so the tests can run again against a stack that
 * already holds data, such as the deployed one. Emails use the reserved example domain, and
 * passwords are random per run: nothing here is a real person or a secret.
 */
public final class TestData {

  /** An account created for one test, with the password needed to log in through the UI. */
  public record Account(String id, String name, String email, String password) {}

  public record Hub(String id, String code, String name) {}

  public record Vehicle(String id, String code) {}

  /** Different on every run, so codes and emails never collide with an earlier run's. */
  private static final String RUN = Long.toString(System.currentTimeMillis(), 36);

  private static final AtomicInteger COUNTER = new AtomicInteger();
  private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");
  private static final String PARTNER_HOTEL = "E2E Partner Hotel";
  private static final int PARTNER_DISCOUNT_PERCENT = 10;
  private static final Duration TELEMETRY_POLL = Duration.ofSeconds(2);

  private final ApiClient api;
  private final String adminToken;

  public TestData(ApiClient api) {
    this.api = api;
    this.adminToken = api.logIn(E2eSettings.adminEmail(), E2eSettings.adminPassword());
  }

  /** A value unique to this run and call, such as "e2e-hub-mf3k2a-4". */
  public static String unique(String prefix) {
    return prefix + "-" + RUN + "-" + COUNTER.incrementAndGet();
  }

  public Account operator() {
    return account("E2E Operator", "OPERATOR", false);
  }

  /** An operator with fieldTechnician set, the only kind a ticket can be assigned to (BR20). */
  public Account technician() {
    return account("E2E Technician", "OPERATOR", true);
  }

  public Account clientManager() {
    return account("E2E Client Manager", "CLIENT_MANAGER", false);
  }

  /** A tourist with a guest account, for journeys that do not test the registration itself. */
  public Account guest() {
    String name = "E2E Tourist";
    String email = newEmail();
    String password = newPassword();
    JsonObject grant =
        api.create("/auth/guest", null, Map.of("name", name, "email", email, "password", password));
    return new Account(grant.get("userId").getAsString(), name, email, password);
  }

  public String tokenOf(Account account) {
    return api.logIn(account.email(), account.password());
  }

  /** A hub with room for 10 vehicles, near the centre of Aveiro. */
  public Hub hub(String operatorToken) {
    String code = unique("e2e-hub");
    String name = "E2E Hub " + code;
    JsonObject hub =
        api.create(
            "/hubs",
            operatorToken,
            Map.of(
                "code",
                code,
                "name",
                name,
                "latitude",
                40.6405,
                "longitude",
                -8.6538,
                "capacity",
                10));
    return new Hub(hub.get("id").getAsString(), code, name);
  }

  /** A vehicle registered at the hub and activated, so it is Available (BR16). */
  public Vehicle activeVehicle(String operatorToken, String hubId, String type) {
    String code = unique("e2e-vehicle");
    JsonObject vehicle =
        api.create("/vehicles", operatorToken, Map.of("code", code, "type", type, "hubId", hubId));
    String id = vehicle.get("id").getAsString();
    api.post("/vehicles/" + id + "/transitions", operatorToken, Map.of("action", "ACTIVATE"));
    return new Vehicle(id, code);
  }

  /** Opens a manual ticket for the vehicle and assigns it to the technician; returns its id. */
  public String assignedTicket(String operatorToken, String vehicleId, String technicianId) {
    JsonObject ticket =
        api.create(
            "/tickets",
            operatorToken,
            Map.of(
                "vehicleId",
                vehicleId,
                "faultCode",
                "FLAT_TIRE",
                "description",
                "Rear tyre flat (end-to-end test)"));
    String id = ticket.get("id").getAsString();
    api.patch("/tickets/" + id + "/assignee", operatorToken, Map.of("technicianId", technicianId));
    return id;
  }

  /**
   * A new stay code at the test's partner hotel (10 % off), valid from yesterday to three days from
   * now. A code links to one account only (BR9), so every run needs its own.
   */
  public String stayCode(String clientManagerToken) {
    LocalDate today = LocalDate.now(LISBON);
    JsonObject stay =
        api.create(
            "/stay-codes",
            clientManagerToken,
            Map.of(
                "accommodationId", partnerHotelId(clientManagerToken),
                "checkIn", today.minusDays(1).toString(),
                "checkOut", today.plusDays(3).toString()));
    return stay.get("code").getAsString();
  }

  /**
   * The test's own partner hotel, with a 10 % discount, so the expected price does not depend on
   * the hotels of the deployment. Created on the first run, found again on the next ones.
   */
  private String partnerHotelId(String clientManagerToken) {
    JsonElement hotels = api.get("/partner-accommodations", clientManagerToken);
    for (JsonElement element : hotels.getAsJsonArray()) {
      JsonObject hotel = element.getAsJsonObject();
      if (PARTNER_HOTEL.equals(hotel.get("name").getAsString())
          && hotel.get("discountPercent").getAsInt() == PARTNER_DISCOUNT_PERCENT) {
        return hotel.get("id").getAsString();
      }
    }
    return api.create(
            "/partner-accommodations",
            clientManagerToken,
            Map.of("name", PARTNER_HOTEL, "discountPercent", PARTNER_DISCOUNT_PERCENT))
        .get("id")
        .getAsString();
  }

  /** A hub and one of its vehicles that the tourist can book now. */
  public record BookableVehicle(Hub hub, String vehicleCode) {}

  /**
   * The first vehicle of the type that the tourist can book now, at any hub. The fleet and its
   * batteries come from the demo fleet and the simulator, so which vehicle that is depends on the
   * stack; telemetry arrives every 10 s, so this waits for it up to {@code patience}.
   */
  public BookableVehicle bookableVehicle(String touristToken, String type, Duration patience) {
    Instant deadline = Instant.now().plus(patience);
    while (true) {
      for (JsonElement element : api.get("/hubs", touristToken).getAsJsonArray()) {
        JsonObject hub = element.getAsJsonObject();
        String hubId = hub.get("id").getAsString();
        JsonElement vehicles = api.get("/hubs/" + hubId + "/vehicles?type=" + type, touristToken);
        for (JsonElement candidate : vehicles.getAsJsonArray()) {
          JsonObject vehicle = candidate.getAsJsonObject();
          if (vehicle.get("bookable").getAsBoolean()) {
            return new BookableVehicle(hubOf(hub), vehicle.get("code").getAsString());
          }
        }
      }
      if (Instant.now().isAfter(deadline)) {
        throw new IllegalStateException("No bookable " + type + " at any hub: is telemetry on?");
      }
      pause(TELEMETRY_POLL);
    }
  }

  /** Another hub than the given one, with a free slot to end a ride at (BR14). */
  public Hub otherHubWithRoom(String token, String hubId) {
    for (JsonElement element : api.get("/hubs", token).getAsJsonArray()) {
      JsonObject hub = element.getAsJsonObject();
      if (!hub.get("id").getAsString().equals(hubId)
          && hub.get("vehiclesHeld").getAsInt() < hub.get("capacity").getAsInt()) {
        return hubOf(hub);
      }
    }
    throw new IllegalStateException("No other hub with a free slot");
  }

  /**
   * Buys a day pass for the tourist, paid with the test card the gateway approves. A booking needs
   * a valid pass that allows the vehicle type (BR4).
   */
  public void dayPass(String touristToken) {
    for (JsonElement element : api.get("/pass-types", touristToken).getAsJsonArray()) {
      JsonObject type = element.getAsJsonObject();
      if ("DAY".equals(type.get("code").getAsString())) {
        api.create(
            "/passes",
            touristToken,
            Map.of("passTypeId", type.get("id").getAsString(), "paymentToken", "tok_approve"));
        return;
      }
    }
    throw new IllegalStateException("No DAY pass type");
  }

  /** The vehicle's lifecycle state, such as "AVAILABLE" (BR16). */
  public String vehicleState(String token, String vehicleId) {
    return api.get("/vehicles/" + vehicleId, token).getAsJsonObject().get("state").getAsString();
  }

  private static Hub hubOf(JsonObject hub) {
    return new Hub(
        hub.get("id").getAsString(), hub.get("code").getAsString(), hub.get("name").getAsString());
  }

  private static void pause(Duration duration) {
    try {
      Thread.sleep(duration.toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted while waiting for telemetry", e);
    }
  }

  private Account account(String name, String role, boolean fieldTechnician) {
    String email = newEmail();
    String password = newPassword();
    JsonObject account =
        api.create(
            "/admin/users",
            adminToken,
            Map.of(
                "name", name,
                "email", email,
                "password", password,
                "role", role,
                "fieldTechnician", fieldTechnician));
    return new Account(account.get("id").getAsString(), name, email, password);
  }

  private static String newEmail() {
    return unique("e2e") + "@e2e.example";
  }

  /** Random and within the 8 to 72 characters the API accepts. */
  private static String newPassword() {
    return "e2e-" + UUID.randomUUID();
  }
}
