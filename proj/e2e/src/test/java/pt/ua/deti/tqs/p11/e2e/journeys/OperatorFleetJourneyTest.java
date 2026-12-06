package pt.ua.deti.tqs.p11.e2e.journeys;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;

import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.e2e.pages.AdminUsersPage;
import pt.ua.deti.tqs.p11.e2e.pages.FleetPage;
import pt.ua.deti.tqs.p11.e2e.pages.LoginPage;
import pt.ua.deti.tqs.p11.e2e.pages.OperatorDashboardPage;
import pt.ua.deti.tqs.p11.e2e.pages.TicketsPage;
import pt.ua.deti.tqs.p11.e2e.support.E2eSettings;
import pt.ua.deti.tqs.p11.e2e.support.E2eTest;
import pt.ua.deti.tqs.p11.e2e.support.TestData;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Account;

/**
 * Scenario S3 (Product Specs 2.2): the platform admin gives Rui an operator account; Rui registers
 * a hub and a new e-bike, activates it, opens a maintenance ticket for it, assigns it to a field
 * technician, and sees the hub and the ticket in his morning fleet check. Only the technician's
 * account is prepared through the API: she is the protagonist of S4, not of this scenario.
 */
@Tag("S3")
@Tag("US08")
@Tag("US10")
@Tag("US12")
@Tag("US13")
@DisplayName("S3: the operator gets an account, registers a vehicle, opens a ticket and sees it")
class OperatorFleetJourneyTest extends E2eTest {

  @Test
  void operatorRegistersVehicleOpensTicketAndSeesBothOnTheDashboard() {
    Account technician = data.technician();
    String name = "Rui Carvalho";
    String email = TestData.unique("rui") + "@e2e.example";
    String password = "e2e-" + UUID.randomUUID();
    String hubCode = TestData.unique("e2e-hub");
    String hubName = "E2E Hub " + hubCode;
    String vehicleCode = TestData.unique("e2e-bike");

    // US13: the admin creates an operator account, which is active at once.
    AdminUsersPage accounts =
        LoginPage.open(page)
            .logIn(E2eSettings.adminEmail(), E2eSettings.adminPassword())
            .manageAccounts();
    accounts.createAccount(name, email, password, "Operator", false);
    assertThat(accounts.accountRow(email)).containsText("Active");

    // The new operator logs in with that account.
    FleetPage fleet = accounts.logOut().logIn(email, password).greets(name).manageFleet();

    // US08: a hub with its capacity, empty at first.
    fleet.registerHub(hubCode, hubName, 10);
    assertThat(fleet.hubRow(hubCode)).containsText("0 of 10");

    // US08, BR16: a new vehicle is Deactivated, and Available once the operator activates it.
    fleet.registerVehicle(vehicleCode, "E-bike", hubCode, hubName);
    assertThat(fleet.vehicleRow(vehicleCode)).containsText("Deactivated");
    fleet.activate(vehicleCode);
    assertThat(fleet.vehicleRow(vehicleCode)).containsText("Available");
    assertThat(fleet.hubRow(hubCode)).containsText("1 of 10");

    // US10, BR20: a manual ticket, assigned to a field technician.
    TicketsPage tickets = fleet.backHome().maintenanceTickets();
    tickets.openTicket(vehicleCode, "BRAKE_WEAR", "Front brake squeaks (end-to-end test)");
    assertThat(tickets.ticketRow(vehicleCode)).containsText("BRAKE_WEAR");
    tickets.assign(vehicleCode, technician.id());
    assertThat(tickets.ticketRow(vehicleCode)).containsText(technician.name());

    // US12: the dashboard counts the vehicle at its hub and lists the ticket with its technician.
    OperatorDashboardPage dashboard = tickets.backHome().operatorDashboard();
    assertThat(dashboard.hubRow(hubCode)).containsText("1 / 10");
    assertThat(dashboard.ticketRow(vehicleCode)).containsText("BRAKE_WEAR");
    assertThat(dashboard.ticketRow(vehicleCode)).containsText(technician.name());
  }
}
