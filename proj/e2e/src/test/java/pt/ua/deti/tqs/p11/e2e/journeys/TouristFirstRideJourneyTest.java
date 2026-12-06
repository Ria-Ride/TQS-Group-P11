package pt.ua.deti.tqs.p11.e2e.journeys;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.e2e.pages.BuyPassPage;
import pt.ua.deti.tqs.p11.e2e.pages.HomePage;
import pt.ua.deti.tqs.p11.e2e.pages.MyRidesPage;
import pt.ua.deti.tqs.p11.e2e.pages.RegisterPage;
import pt.ua.deti.tqs.p11.e2e.pages.SearchPage;
import pt.ua.deti.tqs.p11.e2e.support.E2eTest;
import pt.ua.deti.tqs.p11.e2e.support.TestData;
import pt.ua.deti.tqs.p11.e2e.support.TestData.BookableVehicle;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Hub;

/**
 * Scenario S1 (Product Specs 2.2): Martha creates a guest account, buys a day pass with the stay
 * code of her hotel, finds a bookable e-bike, rides it to another hub and sees the ride and its
 * charges on her dashboard. Only the stay code, which the hotel group issues, is prepared through
 * the API.
 */
@Tag("S1")
@Tag("US01")
@Tag("US02")
@Tag("US03")
@Tag("US04")
@Tag("US06")
@Tag("US07")
@DisplayName("S1: a tourist registers, buys a pass, rides to another hub and sees the ride")
class TouristFirstRideJourneyTest extends E2eTest {

  /** Telemetry arrives every 10 s, so a fresh stack may need a few readings first. */
  private static final Duration TELEMETRY_PATIENCE = Duration.ofSeconds(30);

  /** A vehicle unlocked in a scenario with several hubs rides to another one before it locks. */
  private static final Duration LOCK_PATIENCE = Duration.ofMinutes(10);

  @Test
  void touristRegistersBuysPassRidesToAnotherHubAndSeesTheRide() {
    String stayCode = data.stayCode(data.tokenOf(data.clientManager()));
    String name = "Martha Keller";
    String email = TestData.unique("martha") + "@e2e.example";
    String password = "e2e-" + UUID.randomUUID();

    // US01: a guest account with only a name and an email.
    HomePage home = RegisterPage.open(page).createAccount(name, email, password).greets(name);

    // US03, BR9: the stay code takes 10 % off the day pass, 10.00 becomes 9.00.
    BuyPassPage pass = home.buyPass().choose("Day pass").applyStayCode(stayCode);
    assertThat(pass.payButton()).containsText("9.00");
    pass.payApproved();
    assertThat(pass.issuedPass()).containsText("9.00");

    // US02, BR1: which e-bike is bookable depends on the fleet and its telemetry, so it is looked
    // up first; the page must then show it as bookable at its hub.
    String touristToken = api.logIn(email, password);
    BookableVehicle bike = data.bookableVehicle(touristToken, "E_BIKE", TELEMETRY_PATIENCE);
    String bikeCode = bike.vehicleCode();
    SearchPage search =
        pass.findVehicle().atHub(bike.hub().code(), bike.hub().name()).ofType("E-bike");
    assertThat(search.vehicleRow(bikeCode)).containsText("Bookable");

    // US04: an immediate ride, with the deposit authorized in the payment sandbox.
    search.startRideNow(bikeCode);

    // US06, BR14: the ride ends at another hub with a free slot.
    Hub endHub = data.otherHubWithRoom(touristToken, bike.hub().id());
    MyRidesPage rides = search.myRides();
    assertThat(rides.rideInProgress(bikeCode)).containsText("In progress");
    rides.endRide(bikeCode, endHub.code(), endHub.name(), LOCK_PATIENCE);

    // US07, BR12: the past ride shows its hubs and charges; ended at once, so no overtime.
    Locator pastRide = rides.pastRide(bikeCode);
    assertThat(pastRide).containsText("Ended");
    assertThat(pastRide).containsText(bike.hub().code() + " → " + endHub.code());
    assertThat(rides.detail(pastRide, "Overtime charge")).containsText("0.00");
  }
}
