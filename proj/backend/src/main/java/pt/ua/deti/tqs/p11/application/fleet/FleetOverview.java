package pt.ua.deti.tqs.p11.application.fleet;

import java.util.List;
import java.util.Map;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;

/**
 * The operator's morning fleet check (US12): how many vehicles are in each state across the fleet
 * (every state, zero included) and the status of each hub, ordered by code.
 */
public record FleetOverview(Map<VehicleState, Integer> vehiclesByState, List<HubOverview> hubs) {

  public FleetOverview {
    vehiclesByState = Map.copyOf(vehiclesByState);
    hubs = List.copyOf(hubs);
  }
}
