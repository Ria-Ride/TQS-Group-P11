package pt.ua.deti.tqs.p11.adapter.in.demo;

import java.util.Objects;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import pt.ua.deti.tqs.p11.application.maintenance.TicketManagementUseCase;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;
import pt.ua.deti.tqs.p11.domain.maintenance.TicketState;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.User;

/**
 * Rui Carvalho, the service operator of the demo (KAN-2351). A driving adapter, like a controller:
 * instead of a person clicking, a schedule calls him, and he uses the same use case an operator
 * does (US10). He hands every ticket nobody has yet to the demo field technician, nearest SLA
 * deadline first (the order the use case lists them in, BR19).
 */
public class OperatorPersona {

  private static final Logger LOG = LoggerFactory.getLogger(OperatorPersona.class);

  private final TicketManagementUseCase tickets;
  private final UserRepository users;
  private final EmailAddress technician;

  public OperatorPersona(
      TicketManagementUseCase tickets, UserRepository users, EmailAddress technician) {
    this.tickets = Objects.requireNonNull(tickets, "tickets");
    this.users = Objects.requireNonNull(users, "users");
    this.technician = Objects.requireNonNull(technician, "technician");
  }

  /**
   * Assigns the Open tickets to the technician. A ticket that fails (closed or assigned by a person
   * meanwhile) is logged and skipped, so it does not stop the others.
   *
   * @return how many tickets were assigned
   */
  public int assignOpenTickets() {
    Optional<User> account = users.findByEmail(technician);
    if (account.isEmpty()) {
      LOG.warn("Demo technician {} has no account: no ticket assigned", technician.value());
      return 0;
    }
    int assigned = 0;
    for (MaintenanceTicket ticket : tickets.openTickets()) {
      if (ticket.state() != TicketState.OPEN) {
        continue;
      }
      try {
        tickets.assign(ticket.id(), account.get().id());
        assigned++;
      } catch (RuntimeException e) {
        LOG.warn("Demo operator could not assign ticket {}: {}", ticket.id(), e.getMessage());
      }
    }
    if (assigned > 0) {
      LOG.info("Demo operator assigned {} tickets to {}", assigned, technician.value());
    }
    return assigned;
  }
}
