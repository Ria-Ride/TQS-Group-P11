package pt.ua.deti.tqs.p11.domain.fleet;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * One entry in a vehicle's state history (BR16): from, to, when and at which hub. The history is
 * the source of the availability and utilization KPIs (BR22). from is null only for the
 * registration, when the vehicle enters the fleet as Deactivated.
 *
 * <p>hubId is the hub the time from this change on counts for: the hub the vehicle is at after the
 * change or, when it leaves (InUse, InTransit, Retired), the hub it left. It is null only for
 * changes recorded before the hub was kept (KAN-67) whose hub could not be recovered.
 */
public record VehicleStateChange(
    UUID vehicleId, VehicleState from, VehicleState to, Instant at, UUID hubId) {

  public VehicleStateChange {
    Objects.requireNonNull(vehicleId, "vehicleId");
    Objects.requireNonNull(to, "to");
    Objects.requireNonNull(at, "at");
    if (from == to) {
      throw new IllegalArgumentException("A state change needs two different states: " + to);
    }
  }

  /** The first entry of every vehicle: it enters the fleet as Deactivated. */
  public static VehicleStateChange registration(UUID vehicleId, UUID hubId, Instant at) {
    return new VehicleStateChange(
        vehicleId, null, VehicleState.DEACTIVATED, at, Objects.requireNonNull(hubId, "hubId"));
  }

  /**
   * The change from one version of a vehicle to the next, after a transition. The hub is where the
   * vehicle is afterwards or, if it has left (InUse, InTransit, Retired), the one it left (BR22).
   */
  public static VehicleStateChange between(Vehicle before, Vehicle after, Instant at) {
    if (!before.id().equals(after.id())) {
      throw new IllegalArgumentException("A state change is about one vehicle");
    }
    UUID hubId = after.currentHub().or(before::currentHub).orElse(null);
    return new VehicleStateChange(before.id(), before.state(), after.state(), at, hubId);
  }
}
