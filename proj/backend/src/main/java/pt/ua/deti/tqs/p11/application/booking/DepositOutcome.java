package pt.ua.deti.tqs.p11.application.booking;

import java.util.Objects;
import java.util.Optional;
import pt.ua.deti.tqs.p11.domain.billing.Money;
import pt.ua.deti.tqs.p11.domain.billing.Payment;

/**
 * US07: what happened to the deposit of a booking, read from the payments table and not recomputed,
 * so the tourist sees what was really captured and given back (BR13). When a settlement did not go
 * through, the deposit is still HELD and nothing is shown as captured or released.
 *
 * @param deposit the deposit that was held
 * @param captured what was taken from it; zero unless CAPTURED
 * @param released what was given back; zero while HELD
 */
public record DepositOutcome(DepositStatus status, Money deposit, Money captured, Money released) {

  public DepositOutcome {
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(deposit, "deposit");
    Objects.requireNonNull(captured, "captured");
    Objects.requireNonNull(released, "released");
  }

  /**
   * @param deposit the deposit the booking kept (BR21), used when no payment is recorded
   * @param payment the deposit payment of the booking, if any
   * @throws IllegalStateException for a declined deposit, which never has a booking (BR11)
   */
  public static DepositOutcome of(Money deposit, Optional<Payment> payment) {
    Objects.requireNonNull(deposit, "deposit");
    Objects.requireNonNull(payment, "payment");
    if (payment.isEmpty()) {
      return new DepositOutcome(DepositStatus.HELD, deposit, Money.ZERO, Money.ZERO);
    }
    Payment recorded = payment.get();
    Money held = recorded.amount();
    return switch (recorded.state()) {
      case AUTHORIZED -> new DepositOutcome(DepositStatus.HELD, held, Money.ZERO, Money.ZERO);
      case CAPTURED -> {
        Money taken = recorded.capturedAmount().orElseThrow();
        yield new DepositOutcome(DepositStatus.CAPTURED, held, taken, held.minus(taken));
      }
      case RELEASED -> new DepositOutcome(DepositStatus.RELEASED, held, Money.ZERO, held);
      case DECLINED ->
          throw new IllegalStateException(
              "Payment " + recorded.id() + " is a declined deposit, which has no booking");
    };
  }

  /** What the use cost the tourist: what was taken from the deposit (BR13). */
  public Money total() {
    return captured;
  }
}
