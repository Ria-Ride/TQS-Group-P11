package pt.ua.deti.tqs.p11.application.booking;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import pt.ua.deti.tqs.p11.application.ResultPage;
import pt.ua.deti.tqs.p11.domain.booking.Booking;

/** Port: where bookings are kept, with the rules each one keeps (BR21). */
public interface BookingRepository {

  /** Inserts the booking, or updates it when one with the same id exists (every transition). */
  Booking save(Booking booking);

  Optional<Booking> findById(UUID id);

  /** BR6: the account's Reserved and Active bookings, earliest planned start first. */
  List<Booking> findOngoingByAccount(UUID accountId);

  /**
   * KAN-2397: whether the account has a ride in progress (an Active booking), which only the
   * tourist can end.
   */
  boolean existsActiveByAccount(UUID accountId);

  /** BR7: the Reserved bookings planned to start before this moment; some may still be in time. */
  List<Booking> findReservedStartingBefore(Instant at);

  /** BR3, BR18: a vehicle has at most one Reserved booking. */
  Optional<Booking> findReservedOfVehicle(UUID vehicleId);

  /** The account's bookings, latest planned start first. */
  List<Booking> findByAccount(UUID accountId);

  /**
   * US07: one page of the account's bookings that are over (Completed, Cancelled, Expired), latest
   * planned start first.
   *
   * @param page the page, from 0
   * @param size how many bookings a page has, at least 1
   */
  ResultPage<Booking> findPastByAccount(UUID accountId, int page, int size);

  /** US15: the bookings whose use started in [from, to), whatever their state now. */
  List<Booking> findStartedBetween(Instant from, Instant to);
}
