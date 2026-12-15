package pt.ua.deti.tqs.p11.adapter.in.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.deti.tqs.p11.application.maintenance.TicketManagementUseCase;
import pt.ua.deti.tqs.p11.application.maintenance.TicketNotFoundException;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.maintenance.FaultCode;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.Role;
import pt.ua.deti.tqs.p11.domain.user.User;

/** Rui, the operator persona (KAN-2351): he hands every new ticket to Inês. */
@ExtendWith(MockitoExtension.class)
class OperatorPersonaTest {

  private static final Instant NOW = Instant.parse("2026-12-09T18:00:00Z");
  private static final Duration SLA = Duration.ofHours(24);
  private static final EmailAddress INES_EMAIL = new EmailAddress("ines.duarte@demo.example");
  private static final UUID INES_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final User INES =
      User.account(INES_ID, "Inês Duarte", INES_EMAIL, "x", Role.OPERATOR, true);

  @Mock private TicketManagementUseCase tickets;
  @Mock private UserRepository users;

  private OperatorPersona rui;

  @BeforeEach
  void setUp() {
    rui = new OperatorPersona(tickets, users, INES_EMAIL);
  }

  private static MaintenanceTicket open(int n) {
    return MaintenanceTicket.openFromFault(
        new UUID(0, n), new UUID(1, n), FaultCode.of("FLAT_TIRE"), NOW.minusSeconds(n), SLA);
  }

  @Test
  void assignOpenTickets_givesEveryOpenTicketToTheTechnician_inTheOrderListed() {
    MaintenanceTicket first = open(1);
    MaintenanceTicket second = open(2);
    when(users.findByEmail(INES_EMAIL)).thenReturn(Optional.of(INES));
    when(tickets.openTickets()).thenReturn(List.of(first, second));

    int assigned = rui.assignOpenTickets();

    assertThat(assigned).isEqualTo(2);
    InOrder order = inOrder(tickets);
    order.verify(tickets).assign(first.id(), INES_ID);
    order.verify(tickets).assign(second.id(), INES_ID);
  }

  @Test
  void assignOpenTickets_leavesTicketsThatAlreadyHaveATechnician() {
    MaintenanceTicket assigned = open(1).assignTo(INES);
    MaintenanceTicket started = open(2).assignTo(INES).start(INES_ID);
    MaintenanceTicket fresh = open(3);
    when(users.findByEmail(INES_EMAIL)).thenReturn(Optional.of(INES));
    when(tickets.openTickets()).thenReturn(List.of(assigned, started, fresh));

    assertThat(rui.assignOpenTickets()).isEqualTo(1);
    verify(tickets).assign(fresh.id(), INES_ID);
    verify(tickets, never()).assign(assigned.id(), INES_ID);
    verify(tickets, never()).assign(started.id(), INES_ID);
  }

  /** The demo accounts are made by deploy/seed-demo-users.sh; without them nobody works. */
  @Test
  void assignOpenTickets_withoutTheTechniciansAccount_assignsNothing() {
    when(users.findByEmail(INES_EMAIL)).thenReturn(Optional.empty());

    assertThat(rui.assignOpenTickets()).isZero();
    verify(tickets, never()).assign(any(), any());
  }

  /** A ticket closed or reassigned by a person meanwhile must not stop the rest. */
  @Test
  void assignOpenTickets_aTicketThatFails_doesNotStopTheOthers() {
    MaintenanceTicket gone = open(1);
    MaintenanceTicket next = open(2);
    when(users.findByEmail(INES_EMAIL)).thenReturn(Optional.of(INES));
    when(tickets.openTickets()).thenReturn(List.of(gone, next));
    when(tickets.assign(gone.id(), INES_ID)).thenThrow(new TicketNotFoundException(gone.id()));

    assertThat(rui.assignOpenTickets()).isEqualTo(1);
    verify(tickets).assign(next.id(), INES_ID);
  }
}
