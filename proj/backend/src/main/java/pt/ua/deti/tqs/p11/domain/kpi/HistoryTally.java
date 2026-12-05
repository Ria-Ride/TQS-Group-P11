package pt.ua.deti.tqs.p11.domain.kpi;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleStateChange;

/**
 * BR22: the state history of the fleet turned into time per state over a period, for the whole
 * fleet and for each hub. Each change starts a stretch of time in its "to" state that lasts until
 * the vehicle's next change, or until the end of the period; only the part inside the period
 * counts. The stretch counts for the hub of the change; a change with no hub (recorded before
 * KAN-67) counts for the fleet only.
 */
public final class HistoryTally {

  private final AvailabilityTally fleet;
  private final Map<UUID, AvailabilityTally> hubs;

  private HistoryTally(AvailabilityTally fleet, Map<UUID, AvailabilityTally> hubs) {
    this.fleet = fleet;
    this.hubs = Map.copyOf(hubs);
  }

  /**
   * @param history the changes of any number of vehicles; each vehicle's changes in the order they
   *     happened. Changes before the period are needed to know the state it starts in.
   * @param from start of the period, included
   * @param to end of the period, excluded; for a period still going on, the current instant
   */
  public static HistoryTally of(List<VehicleStateChange> history, Instant from, Instant to) {
    Objects.requireNonNull(from, "from");
    Objects.requireNonNull(to, "to");
    Map<UUID, List<VehicleStateChange>> byVehicle = new LinkedHashMap<>();
    for (VehicleStateChange change : history) {
      byVehicle.computeIfAbsent(change.vehicleId(), id -> new ArrayList<>()).add(change);
    }

    AvailabilityTally fleet = AvailabilityTally.EMPTY;
    Map<UUID, AvailabilityTally> hubs = new HashMap<>();
    for (List<VehicleStateChange> changes : byVehicle.values()) {
      for (int i = 0; i < changes.size(); i++) {
        VehicleStateChange change = changes.get(i);
        Instant end = i + 1 < changes.size() ? changes.get(i + 1).at() : to;
        Duration inPeriod = overlap(change.at(), end, from, to);
        if (inPeriod.isZero()) {
          continue;
        }
        fleet = fleet.plus(change.to(), inPeriod);
        if (change.hubId() != null) {
          hubs.merge(
              change.hubId(),
              AvailabilityTally.EMPTY.plus(change.to(), inPeriod),
              AvailabilityTally::plus);
        }
      }
    }
    return new HistoryTally(fleet, hubs);
  }

  public AvailabilityTally fleet() {
    return fleet;
  }

  /** The tally of one hub; empty if no time counted for it. */
  public AvailabilityTally hub(UUID hubId) {
    return hubs.getOrDefault(hubId, AvailabilityTally.EMPTY);
  }

  /** The part of [start, end) inside [from, to); zero if they do not meet. */
  private static Duration overlap(Instant start, Instant end, Instant from, Instant to) {
    Instant later = start.isAfter(from) ? start : from;
    Instant earlier = end.isBefore(to) ? end : to;
    return earlier.isAfter(later) ? Duration.between(later, earlier) : Duration.ZERO;
  }
}
