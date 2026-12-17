package pt.ua.deti.tqs.p11.adapter.in.web.fleet;

import java.util.UUID;
import pt.ua.deti.tqs.p11.application.fleet.HubAvailability;
import pt.ua.deti.tqs.p11.application.fleet.HubOccupancy;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;

/**
 * A hub, how many vehicles it holds now (BR14) and how many of them a tourist can book now (BR1,
 * BR2), as the search of its vehicles says (KAN-2400).
 */
public record HubResponse(
    UUID id,
    String code,
    String name,
    double latitude,
    double longitude,
    int capacity,
    int vehiclesHeld,
    int vehiclesAvailable) {

  static HubResponse from(HubAvailability availability) {
    return of(availability.hub(), availability.vehiclesHeld(), availability.vehiclesAvailable());
  }

  static HubResponse from(HubOccupancy occupancy, int vehiclesAvailable) {
    return of(occupancy.hub(), occupancy.vehiclesHeld(), vehiclesAvailable);
  }

  private static HubResponse of(Hub hub, int vehiclesHeld, int vehiclesAvailable) {
    return new HubResponse(
        hub.id(),
        hub.code().value(),
        hub.name(),
        hub.position().latitude(),
        hub.position().longitude(),
        hub.capacity(),
        vehiclesHeld,
        vehiclesAvailable);
  }
}
