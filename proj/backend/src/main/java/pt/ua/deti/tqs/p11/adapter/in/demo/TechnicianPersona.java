package pt.ua.deti.tqs.p11.adapter.in.demo;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pt.ua.deti.tqs.p11.application.maintenance.CloseTicketCommand;
import pt.ua.deti.tqs.p11.application.maintenance.TechnicianTicket;
import pt.ua.deti.tqs.p11.application.maintenance.TechnicianTicketsUseCase;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;
import pt.ua.deti.tqs.p11.domain.maintenance.TicketState;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.User;

/**
 * Inês Duarte, the field technician of the demo (KAN-2351). A driving adapter that uses the same
 * use case a technician does (US11): she starts each ticket she is given, and closes it once its
 * repair time has passed, with a record of the work done. Closing the last ticket of a vehicle
 * returns it to service and repairs it in the simulator (BR20).
 *
 * <p>Each repair time is drawn between the shortest and the longest one. It is kept in memory only:
 * after a restart, a ticket already in progress gets a new repair time counted from then.
 */
public class TechnicianPersona {

  private static final Logger LOG = LoggerFactory.getLogger(TechnicianPersona.class);

  /** What she records for each fault the simulator reports; any other is described generically. */
  private static final Map<String, String> WORK_DONE =
      Map.of(
          "BRAKE_WEAR", "Replaced the brake pads and adjusted the brakes",
          "FLAT_TIRE", "Replaced the inner tube and checked the tyre pressure",
          "BATTERY_OVERHEAT", "Replaced the battery pack and checked the charging circuit");

  private final TechnicianTicketsUseCase tickets;
  private final UserRepository users;
  private final EmailAddress me;
  private final Clock clock;
  private final RandomGenerator random;
  private final Duration shortestRepair;
  private final Duration longestRepair;
  private final Map<UUID, Instant> doneAt = new HashMap<>();

  /**
   * @throws IllegalArgumentException if the shortest repair is not positive or the longest is
   *     shorter than it
   */
  public TechnicianPersona(
      TechnicianTicketsUseCase tickets,
      UserRepository users,
      EmailAddress me,
      Clock clock,
      RandomGenerator random,
      Duration shortestRepair,
      Duration longestRepair) {
    this.tickets = Objects.requireNonNull(tickets, "tickets");
    this.users = Objects.requireNonNull(users, "users");
    this.me = Objects.requireNonNull(me, "me");
    this.clock = Objects.requireNonNull(clock, "clock");
    this.random = Objects.requireNonNull(random, "random");
    this.shortestRepair = Objects.requireNonNull(shortestRepair, "shortestRepair");
    this.longestRepair = Objects.requireNonNull(longestRepair, "longestRepair");
    if (shortestRepair.isNegative() || shortestRepair.isZero()) {
      throw new IllegalArgumentException("A repair takes some time: " + shortestRepair);
    }
    if (longestRepair.compareTo(shortestRepair) < 0) {
      throw new IllegalArgumentException(
          "The longest repair (%s) is shorter than the shortest (%s)"
              .formatted(longestRepair, shortestRepair));
    }
  }

  /**
   * One round of work: starts the Assigned tickets and closes the In progress ones whose repair
   * time has passed. A ticket that fails is logged and skipped.
   *
   * @return how many tickets were closed
   */
  public synchronized int work() {
    Optional<User> account = users.findByEmail(me);
    if (account.isEmpty()) {
      LOG.warn("Demo technician {} has no account: no work done", me.value());
      return 0;
    }
    UUID myId = account.get().id();
    Instant now = clock.instant();
    int closed = 0;
    for (TechnicianTicket entry : tickets.myTickets(myId)) {
      MaintenanceTicket ticket = entry.ticket();
      try {
        if (ticket.state() == TicketState.ASSIGNED) {
          tickets.start(ticket.id(), myId);
          doneAt.put(ticket.id(), now.plus(repairTime()));
        } else if (ticket.state() == TicketState.IN_PROGRESS) {
          Instant due = doneAt.computeIfAbsent(ticket.id(), id -> now.plus(repairTime()));
          if (!now.isBefore(due)) {
            tickets.close(new CloseTicketCommand(ticket.id(), myId, workDone(ticket)));
            doneAt.remove(ticket.id());
            closed++;
            LOG.info("Demo technician closed ticket {} of {}", ticket.id(), entry.vehicleCode());
          }
        }
      } catch (RuntimeException e) {
        LOG.warn("Demo technician could not work on ticket {}: {}", ticket.id(), e.getMessage());
      }
    }
    return closed;
  }

  private Duration repairTime() {
    long spread = longestRepair.minus(shortestRepair).toSeconds();
    return shortestRepair.plusSeconds(spread == 0 ? 0 : random.nextLong(spread + 1));
  }

  private static String workDone(MaintenanceTicket ticket) {
    String fault = ticket.faultCode().value();
    return WORK_DONE.getOrDefault(fault, "Inspected and repaired " + fault);
  }
}
