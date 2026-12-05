package pt.ua.deti.tqs.p11.e2e.journeys;

import static com.microsoft.playwright.assertions.PlaywrightAssertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.e2e.pages.LoginPage;
import pt.ua.deti.tqs.p11.e2e.pages.TechnicianTicketsPage;
import pt.ua.deti.tqs.p11.e2e.support.E2eTest;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Account;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Hub;
import pt.ua.deti.tqs.p11.e2e.support.TestData.Vehicle;

/**
 * Scenario S4 (Product Specs 2.2): Inês, a field technician, sees the ticket assigned to her,
 * starts the work and closes it with a record of what she did; the vehicle is back in service. The
 * operator's side (US10: the vehicle, the ticket, the assignment) is prepared through the API.
 */
@Tag("S4")
@Tag("US11")
@DisplayName("S4: the technician closes a ticket and the vehicle is back in service")
class TechnicianTicketJourneyTest extends E2eTest {

  @Test
  void technicianClosesTicketAndVehicleReturnsToService() {
    Account operator = data.operator();
    Account technician = data.technician();
    String operatorToken = data.tokenOf(operator);
    Hub hub = data.hub(operatorToken);
    Vehicle vehicle = data.activeVehicle(operatorToken, hub.id(), "E_BIKE");
    data.assignedTicket(operatorToken, vehicle.id(), technician.id());
    assertEquals(
        "MAINTENANCE",
        data.vehicleState(operatorToken, vehicle.id()),
        "a ticket sends the vehicle to maintenance (BR18)");

    TechnicianTicketsPage tickets =
        LoginPage.open(page)
            .logIn(technician.email(), technician.password())
            .greets(technician.name())
            .myTickets();
    assertThat(tickets.ticketRow(vehicle.code())).containsText("FLAT_TIRE");

    tickets.start(vehicle.code());
    assertThat(tickets.ticketRow(vehicle.code())).containsText("In progress");

    // BR20: closing needs a record of the work done; a closed ticket leaves the list.
    tickets.close(vehicle.code(), "Replaced the rear inner tube and checked the brakes.");
    assertThat(tickets.ticketRow(vehicle.code())).hasCount(0);

    // BR20: with no other open ticket, the vehicle is Available again for tourists.
    assertEquals("AVAILABLE", data.vehicleState(operatorToken, vehicle.id()));
  }
}
