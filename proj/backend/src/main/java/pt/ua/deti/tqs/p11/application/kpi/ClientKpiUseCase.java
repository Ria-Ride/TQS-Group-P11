package pt.ua.deti.tqs.p11.application.kpi;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import pt.ua.deti.tqs.p11.application.booking.BookingRepository;
import pt.ua.deti.tqs.p11.application.fleet.HubNotFoundException;
import pt.ua.deti.tqs.p11.application.fleet.HubRepository;
import pt.ua.deti.tqs.p11.application.fleet.VehicleStateChangeRepository;
import pt.ua.deti.tqs.p11.application.maintenance.TicketRepository;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.fleet.Hub;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleState;
import pt.ua.deti.tqs.p11.domain.fleet.VehicleStateChange;
import pt.ua.deti.tqs.p11.domain.kpi.AvailabilityTally;
import pt.ua.deti.tqs.p11.domain.kpi.HistoryTally;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;

/**
 * The KPIs of the client manager (US15). Read-only.
 *
 * <p>Business KPIs cover a period of UTC days, both ends included; the web UI shows them in the
 * viewer's time zone. Availability and utilization per hub come from the state history (BR22,
 * {@link HistoryTally}); a hub is below the SLA when its availability is under the target of the
 * service level. A use is a booking whose use started that day, counted at its start hub. The time
 * to repair of a ticket is from opening to closing; it counts in the period it was closed in, for
 * the hub where its vehicle entered Maintenance.
 *
 * <p>Technical metrics are read from {@link TechnicalMetricsPort} and compared with the {@link
 * Slo}.
 */
public class ClientKpiUseCase {

  /** Without dates, the period is the last 7 days up to today. */
  static final int DEFAULT_DAYS = 7;

  /** The longest period one request can ask for, so it never reads years of history. */
  static final int MAX_DAYS = 366;

  private final VehicleStateChangeRepository history;
  private final BookingRepository bookings;
  private final TicketRepository tickets;
  private final HubRepository hubs;
  private final ServiceLevelRepository serviceLevels;
  private final TechnicalMetricsPort metrics;
  private final Slo slo;
  private final Clock clock;

  public ClientKpiUseCase(
      VehicleStateChangeRepository history,
      BookingRepository bookings,
      TicketRepository tickets,
      HubRepository hubs,
      ServiceLevelRepository serviceLevels,
      TechnicalMetricsPort metrics,
      Slo slo,
      Clock clock) {
    this.history = Objects.requireNonNull(history, "history");
    this.bookings = Objects.requireNonNull(bookings, "bookings");
    this.tickets = Objects.requireNonNull(tickets, "tickets");
    this.hubs = Objects.requireNonNull(hubs, "hubs");
    this.serviceLevels = Objects.requireNonNull(serviceLevels, "serviceLevels");
    this.metrics = Objects.requireNonNull(metrics, "metrics");
    this.slo = Objects.requireNonNull(slo, "slo");
    this.clock = Objects.requireNonNull(clock, "clock");
  }

  /**
   * The business KPIs of the period, for every hub or only one.
   *
   * <p>Reads the whole state history before the end of the period and counts in memory: fine for a
   * fleet of a few hundred vehicles and a few months of history. If the k6 load test (KAN-753)
   * shows it is too slow, read only the last change before the period plus the changes inside it.
   *
   * @param from first day, or null with to for the last 7 days
   * @param to last day, included, or null with from
   * @param hubId the hub to show, or null for every hub
   * @throws InvalidPeriodException if only one date is given, from is after to, or the period is
   *     longer than 366 days
   * @throws HubNotFoundException if the hub does not exist
   */
  public BusinessKpis business(LocalDate from, LocalDate to, UUID hubId) {
    Instant now = clock.instant();
    Period period = period(from, to, LocalDate.ofInstant(now, ZoneOffset.UTC));
    LocalDate first = period.first();
    LocalDate last = period.last();
    Instant start = first.atStartOfDay(ZoneOffset.UTC).toInstant();
    Instant end = last.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    // Time still to come does not count: a period that includes today ends now.
    Instant countedUntil = end.isAfter(now) ? now : end;

    List<Hub> shown = shownHubs(hubId);
    List<VehicleStateChange> changes = history.findAllBefore(countedUntil);
    HistoryTally tally = HistoryTally.of(changes, start, countedUntil);
    ServiceLevel serviceLevel = serviceLevels.current();
    List<HubKpis> hubKpis =
        shown.stream()
            .map(hub -> {
              AvailabilityTally hubTally = tally.hub(hub.id());
              return new HubKpis(hub, hubTally, hubTally.isBelow(serviceLevel));
            })
            .toList();

    return new BusinessKpis(
        first,
        last,
        serviceLevel,
        tally.fleet(),
        hubKpis,
        usesPerDay(first, last, bookings.findStartedBetween(start, end), hubId),
        averageTimeToRepair(tickets.findClosedBetween(start, end), changes, hubId));
  }

  public TechnicalKpis technical() {
    return new TechnicalKpis(metrics.read(), slo);
  }

  private static Period period(LocalDate from, LocalDate to, LocalDate today) {
    if (from == null && to == null) {
      return new Period(today.minusDays(DEFAULT_DAYS - 1L), today);
    }
    if (from == null || to == null) {
      throw new InvalidPeriodException("Give both the first and the last day, or neither");
    }
    if (from.isAfter(to)) {
      throw new InvalidPeriodException("The first day %s is after the last %s".formatted(from, to));
    }
    if (ChronoUnit.DAYS.between(from, to) + 1 > MAX_DAYS) {
      throw new InvalidPeriodException("A period is at most %d days".formatted(MAX_DAYS));
    }
    return new Period(from, to);
  }

  /** Both days included. */
  private record Period(LocalDate first, LocalDate last) {}

  private List<Hub> shownHubs(UUID hubId) {
    if (hubId != null) {
      return List.of(hubs.findById(hubId).orElseThrow(() -> new HubNotFoundException(hubId)));
    }
    return hubs.findAll().stream().sorted(Comparator.comparing(hub -> hub.code().value())).toList();
  }

  private static List<DailyUses> usesPerDay(
      LocalDate first, LocalDate last, List<Booking> started, UUID hubId) {
    Map<LocalDate, Integer> perDay = new LinkedHashMap<>();
    for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
      perDay.put(day, 0);
    }
    for (Booking booking : started) {
      if (hubId == null || hubId.equals(booking.terms().startHubId())) {
        perDay.computeIfPresent(
            LocalDate.ofInstant(booking.startedAt(), ZoneOffset.UTC), (day, uses) -> uses + 1);
      }
    }
    return perDay.entrySet().stream()
        .map(entry -> new DailyUses(entry.getKey(), entry.getValue()))
        .toList();
  }

  private static Optional<Duration> averageTimeToRepair(
      List<MaintenanceTicket> closed, List<VehicleStateChange> changes, UUID hubId) {
    List<Duration> repairs =
        closed.stream()
            .filter(ticket -> hubId == null || hubId.equals(repairHub(ticket, changes)))
            .map(ticket -> Duration.between(ticket.openedAt(), ticket.closedAt()))
            .toList();
    if (repairs.isEmpty()) {
      return Optional.empty();
    }
    Duration total = repairs.stream().reduce(Duration.ZERO, Duration::plus);
    return Optional.of(total.dividedBy(repairs.size()));
  }

  /**
   * The hub where the ticket's vehicle last entered Maintenance before the ticket was closed, or
   * null if the history does not say. A fault during a ride opens the ticket before the vehicle
   * enters Maintenance (at the end of the ride), so the closing, not the opening, is the bound.
   */
  private static UUID repairHub(MaintenanceTicket ticket, List<VehicleStateChange> changes) {
    UUID hub = null;
    for (VehicleStateChange change : changes) {
      if (change.vehicleId().equals(ticket.vehicleId())
          && change.to() == VehicleState.MAINTENANCE
          && !change.at().isAfter(ticket.closedAt())) {
        hub = change.hubId();
      }
    }
    return hub;
  }
}
