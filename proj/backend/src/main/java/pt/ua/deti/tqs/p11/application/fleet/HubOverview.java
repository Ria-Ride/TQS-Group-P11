package pt.ua.deti.tqs.p11.application.fleet;

import java.util.Map;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;

/**
 * One hub in the fleet overview (US12): the vehicles it holds per state (only the states of a
 * vehicle at a hub, zero included), how many it holds in all (BR14), and whether it is nearly empty
 * (BR24) or full (BR14). Both can be true, for a hub full of vehicles nobody can rent.
 */
public record HubOverview(
    Hub hub,
    Map<VehicleState, Integer> vehiclesByState,
    int held,
    boolean nearlyEmpty,
    boolean full) {

  public HubOverview {
    vehiclesByState = Map.copyOf(vehiclesByState);
  }
}
