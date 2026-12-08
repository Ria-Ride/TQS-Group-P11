package pt.ua.deti.tqs.p11.application.fleet;

import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleType;

/**
 * What the public feed (T9) says about a hub: how many vehicles it holds (BR14) and how many of
 * each type a tourist can book now (BR1, BR2). Every type is in availableByType, with 0 when none
 * can be booked, in the order of {@link VehicleType}.
 */
public record HubAvailability(
    Hub hub, int vehiclesHeld, Map<VehicleType, Integer> availableByType) {

  public HubAvailability {
    Objects.requireNonNull(hub, "hub");
    Objects.requireNonNull(availableByType, "availableByType");
    Map<VehicleType, Integer> everyType = new EnumMap<>(VehicleType.class);
    for (VehicleType type : VehicleType.values()) {
      everyType.put(type, availableByType.getOrDefault(type, 0));
    }
    availableByType = Collections.unmodifiableMap(everyType);
  }

  /** The vehicles a tourist can book now, of every type. */
  public int vehiclesAvailable() {
    return availableByType.values().stream().mapToInt(Integer::intValue).sum();
  }

  /** BR14: how many more vehicles fit, for example a vehicle returned at the end of a ride. */
  public int freeSlots() {
    return Math.max(0, hub.capacity() - vehiclesHeld);
  }
}
