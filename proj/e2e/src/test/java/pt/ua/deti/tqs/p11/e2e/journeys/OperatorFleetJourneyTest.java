package pt.ua.deti.tqs.p11.e2e.journeys;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.e2e.pages.FleetPage;
import pt.ua.deti.tqs.p11.e2e.pages.LoginPage;
import pt.ua.deti.tqs.p11.e2e.pages.OperatorDashboardPage;
import pt.ua.deti.tqs.p11.e2e.support.E2eTest;
import pt.ua.deti.tqs.p11.e2e.support.TestData;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Account;

/**
 * Scenario S3 (Product Specs 2.2): Rui, the fleet operator, registers a hub and a new e-bike,
 * activates it, and sees it in his morning fleet check. Only his account is prepared through the
 * API; the hub and the vehicle are created through the UI.
 */
@Tag("S3")
@Tag("US08")
@Tag("US12")
@DisplayName("S3: the operator registers a hub and a vehicle, activates it and sees it")
class OperatorFleetJourneyTest extends E2eTest {

  @Test
  void operatorRegistersAndActivatesVehicleAndSeesItOnTheDashboard() {
    Account operator = data.operator();
    String hubCode = TestData.unique("e2e-hub");
    String hubName = "E2E Hub " + hubCode;
    String vehicleCode = TestData.unique("e2e-bike");

    FleetPage fleet =
        LoginPage.open(page)
            .logIn(operator.email(), operator.password())
            .greets(operator.name())
            .manageFleet();

    // US08: a hub with its capacity, empty at first.
    fleet.registerHub(hubCode, hubName, 10);
    assertThat(fleet.hubRow(hubCode)).containsText("0 of 10");

    // US08, BR16: a new vehicle is Deactivated, and Available once the operator activates it.
    fleet.registerVehicle(vehicleCode, "E-bike", hubCode, hubName);
    assertThat(fleet.vehicleRow(vehicleCode)).containsText("Deactivated");
    fleet.activate(vehicleCode);
    assertThat(fleet.vehicleRow(vehicleCode)).containsText("Available");
    assertThat(fleet.hubRow(hubCode)).containsText("1 of 10");

    // US12: the dashboard counts the vehicle at its hub.
    OperatorDashboardPage dashboard = fleet.backToDashboard();
    assertThat(dashboard.hubRow(hubCode)).containsText("1 / 10");
  }
}
