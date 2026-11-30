package pt.ua.deti.tqs.p11.application.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import pt.ua.deti.tqs.p11.domain.billing.Money;
import pt.ua.deti.tqs.p11.domain.billing.Payment;

/**
 * US07: what happened to the deposit of a booking, read from the payments table and not recomputed,
 * so the dashboard shows what was really captured and released (BR13).
 */
class DepositOutcomeTest {

  private static final UUID ID = UUID.randomUUID();
  private static final UUID ANA = UUID.randomUUID();
  private static final UUID BOOKING = UUID.randomUUID();
  private static final Instant AT = Instant.parse("2026-11-26T10:00:00Z");
  private static final Money DEPOSIT = Money.of("30.00");

  private static DepositOutcome of(Payment payment) {
    return DepositOutcome.of(DEPOSIT, Optional.of(payment));
  }

  @Test
  void heldDeposit_isHeldWithNothingCapturedOrReleased() {
    DepositOutcome outcome = of(Payment.depositAuthorized(ID, ANA, DEPOSIT, "au_1", BOOKING, AT));

    assertThat(outcome)
        .isEqualTo(new DepositOutcome(DepositStatus.HELD, DEPOSIT, Money.ZERO, Money.ZERO));
    assertThat(outcome.total()).isEqualTo(Money.ZERO);
  }

  /** BR13 as in US06: 4.00 taken from the 30.00 deposit, 26.00 given back; the total is 4.00. */
  @Test
  void capturedDeposit_isWhatWasTakenAndTheRestReleased() {
    DepositOutcome outcome =
        of(Payment.depositCaptured(ID, ANA, DEPOSIT, Money.of("4.00"), "au_1", BOOKING, AT));

    assertThat(outcome)
        .isEqualTo(
            new DepositOutcome(
                DepositStatus.CAPTURED, DEPOSIT, Money.of("4.00"), Money.of("26.00")));
    assertThat(outcome.total()).isEqualTo(Money.of("4.00"));
  }

  /** BR13: a charge above the deposit takes all of it and gives nothing back. */
  @Test
  void wholeDepositCaptured_releasesNothing() {
    DepositOutcome outcome =
        of(Payment.depositCaptured(ID, ANA, DEPOSIT, DEPOSIT, "au_1", BOOKING, AT));

    assertThat(outcome.captured()).isEqualTo(DEPOSIT);
    assertThat(outcome.released()).isEqualTo(Money.ZERO);
    assertThat(outcome.total()).isEqualTo(DEPOSIT);
  }

  /** BR13, BR18: a cancelled, expired or in-time booking gets the whole deposit back. */
  @Test
  void releasedDeposit_isReleasedInFullWithNothingCaptured() {
    DepositOutcome outcome = of(Payment.depositReleased(ID, ANA, DEPOSIT, "au_1", BOOKING, AT));

    assertThat(outcome)
        .isEqualTo(new DepositOutcome(DepositStatus.RELEASED, DEPOSIT, Money.ZERO, DEPOSIT));
    assertThat(outcome.total()).isEqualTo(Money.ZERO);
  }

  /** No deposit recorded: nothing settled as far as the payments show, never a made-up release. */
  @Test
  void noPayment_isHeldWithTheBookingsDeposit() {
    assertThat(DepositOutcome.of(DEPOSIT, Optional.empty()))
        .isEqualTo(new DepositOutcome(DepositStatus.HELD, DEPOSIT, Money.ZERO, Money.ZERO));
  }

  /** BR11: a declined deposit never has a booking, so it cannot be one's outcome. */
  @Test
  void declinedDeposit_isRefused() {
    Optional<Payment> declined =
        Optional.of(Payment.depositDeclined(ID, ANA, DEPOSIT, "card_declined", AT));

    assertThatThrownBy(() -> DepositOutcome.of(DEPOSIT, declined))
        .isInstanceOf(IllegalStateException.class);
  }
}
