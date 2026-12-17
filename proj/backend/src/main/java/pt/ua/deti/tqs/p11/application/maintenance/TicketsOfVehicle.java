package pt.ua.deti.tqs.p11.application.maintenance;

import java.util.Objects;
import java.util.UUID;
import pt.ua.deti.tqs.p11.application.fleet.OpenTickets;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;

/**
 * What Maintenance does for Fleet (BR16): tells whether a vehicle has open tickets, and cancels
 * them when it is retired. It runs inside Fleet's transaction, with the vehicle locked, so no
 * ticket is opened, started or closed meanwhile.
 */
public class TicketsOfVehicle implements OpenTickets {

  private final TicketRepository tickets;

  public TicketsOfVehicle(TicketRepository tickets) {
    this.tickets = Objects.requireNonNull(tickets, "tickets");
  }

  @Override
  public boolean existFor(UUID vehicleId) {
    return tickets.existsOpenFor(vehicleId);
  }

  @Override
  public void cancelFor(UUID vehicleId) {
    tickets.findOpenOf(vehicleId).stream().map(MaintenanceTicket::cancel).forEach(tickets::save);
  }
}
