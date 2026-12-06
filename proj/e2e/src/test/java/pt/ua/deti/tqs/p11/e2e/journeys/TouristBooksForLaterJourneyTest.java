package pt.ua.deti.tqs.p11.e2e.journeys;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import com.microsoft.playwright.Locator;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.e2e.pages.LoginPage;
import pt.ua.deti.tqs.p11.e2e.pages.MyRidesPage;
import pt.ua.deti.tqs.p11.e2e.pages.SearchPage;
import pt.ua.deti.tqs.p11.e2e.support.E2eTest;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Account;
import pt.ua.deti.tqs.p11.e2e.support.TestData.BookableVehicle;

/**
 * US05: a tourist books an e-bike for later, sees the reservation on her dashboard, changes her
 * plans and cancels it, and gets the whole deposit back. Her account and day pass are prepared
 * through the API: S1 already tests buying a pass through the UI.
 */
@Tag("US05")
@DisplayName("US05: a tourist books a vehicle for later, cancels it and gets the deposit back")
class TouristBooksForLaterJourneyTest extends E2eTest {

  /** Telemetry arrives every 10 s, so a fresh stack may need a few readings first. */
  private static final Duration TELEMETRY_PATIENCE = Duration.ofSeconds(30);

  /** The browser runs on Lisbon time (E2eTest), so the start is entered in Lisbon time. */
  private static final ZoneId LISBON = ZoneId.of("Europe/Lisbon");

  @Test
  void touristBooksForLaterCancelsAndGetsTheWholeDepositBack() {
    Account tourist = data.guest();
    String touristToken = data.tokenOf(tourist);
    data.dayPass(touristToken);
    BookableVehicle bike = data.bookableVehicle(touristToken, "E_BIKE", TELEMETRY_PATIENCE);
    String bikeCode = bike.vehicleCode();
    LocalDateTime start = LocalDateTime.now(LISBON).plusMinutes(30).truncatedTo(ChronoUnit.MINUTES);

    // BR4, BR11: a booking within the pass validity, with the deposit authorized.
    SearchPage search =
        LoginPage.open(page)
            .logIn(tourist.email(), tourist.password())
            .greets(tourist.name())
            .findVehicle()
            .atHub(bike.hub().code(), bike.hub().name())
            .ofType("E-bike");
    search.bookForLater(bikeCode, start);

    MyRidesPage rides = search.myRides();
    assertThat(rides.reservation(bikeCode)).containsText("Reserved");

    // BR13: a cancelled booking gives the whole deposit back.
    rides.cancel(bikeCode);
    Locator cancelled = rides.pastRide(bikeCode);
    assertThat(cancelled).containsText("Cancelled");
    assertThat(cancelled).containsText("You cancelled it.");
    assertThat(cancelled).containsText("was released in full");
  }
}
