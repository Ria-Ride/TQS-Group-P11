package pt.ua.deti.tqs.p11.adapter.in.demo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import pt.ua.deti.tqs.p11.application.maintenance.CloseTicketCommand;
import pt.ua.deti.tqs.p11.application.maintenance.TechnicianTicket;
import pt.ua.deti.tqs.p11.application.maintenance.TechnicianTicketsUseCase;
import pt.ua.deti.tqs.p11.application.user.UserRepository;
import pt.ua.deti.tqs.p11.domain.maintenance.FaultCode;
import pt.ua.deti.tqs.p11.domain.maintenance.MaintenanceTicket;
import pt.ua.deti.tqs.p11.domain.user.EmailAddress;
import pt.ua.deti.tqs.p11.domain.user.Role;
import pt.ua.deti.tqs.p11.domain.user.User;

/**
 * Inês, the field technician persona (KAN-2351): she starts each ticket she is given and closes it
 * after a repair time drawn between the shortest and the longest one, with a record of the work.
 */
@ExtendWith(MockitoExtension.class)
class TechnicianPersonaTest {

  private static final Instant NOW = Instant.parse("2026-12-09T18:00:00Z");
  private static final Duration SLA = Duration.ofHours(24);
  private static final Duration TEN_MINUTES = Duration.ofMinutes(10);
  private static final EmailAddress INES_EMAIL = new EmailAddress("ines.duarte@demo.example");
  private static final UUID INES_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
  private static final User INES =
      User.account(INES_ID, "Inês Duarte", INES_EMAIL, "x", Role.OPERATOR, true);

  @Mock private TechnicianTicketsUseCase tickets;
  @Mock private UserRepository users;

  private final MutableClock clock = new MutableClock(NOW);

  /** Lenient: the constructor tests never look her up. */
  @BeforeEach
  void inesHasAnAccount() {
    lenient().when(users.findByEmail(INES_EMAIL)).thenReturn(Optional.of(INES));
  }

  /** A persona whose repairs all take exactly the given time. */
  private TechnicianPersona ines(Duration repair) {
    return new TechnicianPersona(tickets, users, INES_EMAIL, clock, new Random(7), repair, repair);
  }

  private static MaintenanceTicket assigned(String fault) {
    return MaintenanceTicket.openFromFault(
            new UUID(0, 1), new UUID(1, 1), FaultCode.of(fault), NOW.minusSeconds(60), SLA)
        .assignTo(INES);
  }

  /** Only the ticket matters to the persona; the rest is what the use case adds for people. */
  private static TechnicianTicket onHerList(MaintenanceTicket ticket) {
    return new TechnicianTicket(ticket, "bike-0006", "hub-01", "Estação", null, false);
  }

  private void herListIs(MaintenanceTicket... list) {
    when(tickets.myTickets(INES_ID))
        .thenReturn(List.of(list).stream().map(TechnicianPersonaTest::onHerList).toList());
  }

  @Test
  void work_assignedTicket_isStarted_butNotClosedInTheSameStep() {
    MaintenanceTicket ticket = assigned("FLAT_TIRE");
    herListIs(ticket);

    int closed = ines(TEN_MINUTES).work();

    assertThat(closed).isZero();
    verify(tickets).start(ticket.id(), INES_ID);
    verify(tickets, never()).close(any());
  }

  /** Boundary: one second before the repair time the ticket is still open; at it, closed. */
  @Test
  void work_startedTicket_isClosedOnceItsRepairTimeHasPassed() {
    TechnicianPersona persona = ines(TEN_MINUTES);
    MaintenanceTicket ticket = assigned("FLAT_TIRE");
    herListIs(ticket);
    persona.work();
    herListIs(ticket.start(INES_ID));

    clock.set(NOW.plus(TEN_MINUTES).minusSeconds(1));
    assertThat(persona.work()).isZero();
    verify(tickets, never()).close(any());

    clock.set(NOW.plus(TEN_MINUTES));
    assertThat(persona.work()).isEqualTo(1);
    verify(tickets).close(any());
  }

  @Test
  void work_repairTimes_areDrawnBetweenTheShortestAndTheLongest() {
    Duration shortest = Duration.ofMinutes(10);
    Duration longest = Duration.ofMinutes(40);
    for (long seed = 1; seed <= 20; seed++) {
      clearInvocations(tickets);
      clock.set(NOW);
      TechnicianPersona persona =
          new TechnicianPersona(
              tickets, users, INES_EMAIL, clock, new Random(seed), shortest, longest);
      MaintenanceTicket ticket = assigned("FLAT_TIRE");
      herListIs(ticket);
      persona.work();
      herListIs(ticket.start(INES_ID));

      clock.set(NOW.plus(shortest).minusSeconds(1));
      assertThat(persona.work()).as("seed %d before the shortest", seed).isZero();
      clock.set(NOW.plus(longest));
      assertThat(persona.work()).as("seed %d at the longest", seed).isEqualTo(1);
    }
  }

  /** After a restart she does not remember when she began, so the repair counts from now. */
  @Test
  void work_ticketAlreadyInProgressWhenSheStarts_isGivenAFullRepairTimeFromNow() {
    TechnicianPersona persona = ines(TEN_MINUTES);
    herListIs(assigned("FLAT_TIRE").start(INES_ID));

    assertThat(persona.work()).isZero();
    clock.set(NOW.plus(TEN_MINUTES));
    assertThat(persona.work()).isEqualTo(1);
  }

  @ParameterizedTest
  @CsvSource({
    "BRAKE_WEAR, Replaced the brake pads and adjusted the brakes",
    "FLAT_TIRE, Replaced the inner tube and checked the tyre pressure",
    "BATTERY_OVERHEAT, Replaced the battery pack and checked the charging circuit",
    "LOOSE_HANDLEBAR, Inspected and repaired LOOSE_HANDLEBAR",
  })
  void work_closingRecordsTheWorkDoneForTheFault(String fault, String workDone) {
    TechnicianPersona persona = ines(TEN_MINUTES);
    MaintenanceTicket started = assigned(fault).start(INES_ID);
    herListIs(started);
    persona.work();
    clock.set(NOW.plus(TEN_MINUTES));

    persona.work();

    ArgumentCaptor<CloseTicketCommand> command = ArgumentCaptor.forClass(CloseTicketCommand.class);
    verify(tickets).close(command.capture());
    assertThat(command.getValue())
        .isEqualTo(new CloseTicketCommand(started.id(), INES_ID, workDone));
  }

  @Test
  void work_withoutHerAccount_doesNothing() {
    when(users.findByEmail(INES_EMAIL)).thenReturn(Optional.empty());

    assertThat(ines(TEN_MINUTES).work()).isZero();
    verify(tickets, never()).myTickets(any());
  }

  @Test
  void new_longestShorterThanShortest_isRefused() {
    Random random = new Random(7);
    Duration nine = Duration.ofMinutes(9);

    assertThatThrownBy(() ->
            new TechnicianPersona(tickets, users, INES_EMAIL, clock, random, TEN_MINUTES, nine))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void new_shortestRepairThatIsNotPositive_isRefused() {
    Random random = new Random(7);

    assertThatThrownBy(() ->
            new TechnicianPersona(
                tickets, users, INES_EMAIL, clock, random, Duration.ZERO, TEN_MINUTES))
        .isInstanceOf(IllegalArgumentException.class);
  }

  /** A clock the test moves by hand. */
  private static final class MutableClock extends Clock {
    private Instant now;

    MutableClock(Instant now) {
      this.now = now;
    }

    void set(Instant instant) {
      now = instant;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return now;
    }
  }
}
