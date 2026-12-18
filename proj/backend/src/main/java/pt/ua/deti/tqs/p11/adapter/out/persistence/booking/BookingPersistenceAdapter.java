package pt.ua.deti.tqs.p11.adapter.out.persistence.booking;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import pt.ua.deti.tqs.p11.application.ResultPage;
import pt.ua.deti.tqs.p11.application.booking.BookingRepository;
import pt.ua.deti.tqs.p11.domain.booking.Booking;
import pt.ua.deti.tqs.p11.domain.booking.BookingRefusal;
import pt.ua.deti.tqs.p11.domain.booking.BookingRefusedException;
import pt.ua.deti.tqs.p11.domain.booking.BookingState;

/**
 * BookingRepository backed by PostgreSQL through Spring Data JPA. Saves are flushed at once, so a
 * broken database rule fails the save itself; a second ongoing booking of a vehicle (BR3) is
 * refused as the business rule it is, the same refusal a tourist gets for a taken vehicle.
 */
@Component
class BookingPersistenceAdapter implements BookingRepository {

  private final SpringDataBookingRepository repository;

  static final String ONGOING_VEHICLE_INDEX = "uk_bookings_ongoing_vehicle";

  /** The states that hold a vehicle and a period, as BookingState says. */
  private static final List<BookingState> ONGOING =
      Arrays.stream(BookingState.values()).filter(BookingState::isOngoing).toList();

  /** US07: the states of a booking that is over, the rest of BookingState. */
  private static final List<BookingState> PAST =
      Arrays.stream(BookingState.values()).filter(state -> !state.isOngoing()).toList();

  /** Latest planned start first; the id breaks ties, so pages never repeat or skip a booking. */
  private static final Sort LATEST_FIRST =
      Sort.by(Sort.Direction.DESC, "plannedStart").and(Sort.by(Sort.Direction.DESC, "id"));

  BookingPersistenceAdapter(SpringDataBookingRepository repository) {
    this.repository = repository;
  }

  /**
   * @throws BookingRefusedException with VEHICLE_NOT_AVAILABLE if the vehicle already has a
   *     Reserved or Active booking (BR3): the safety net under the use case's vehicle lock
   */
  @Override
  public Booking save(Booking booking) {
    try {
      return repository.saveAndFlush(BookingJpaEntity.from(booking)).toDomain();
    } catch (DataIntegrityViolationException e) {
      if (isOngoingVehicleConflict(e)) {
        throw new BookingRefusedException(BookingRefusal.VEHICLE_NOT_AVAILABLE);
      }
      throw e;
    }
  }

  private static boolean isOngoingVehicleConflict(DataIntegrityViolationException e) {
    String cause = e.getMostSpecificCause().getMessage();
    return cause != null && cause.contains(ONGOING_VEHICLE_INDEX);
  }

  @Override
  public Optional<Booking> findById(UUID id) {
    return repository.findById(id).map(BookingJpaEntity::toDomain);
  }

  @Override
  public List<Booking> findOngoingByAccount(UUID accountId) {
    return repository.findByAccountIdAndStateInOrderByPlannedStartAsc(accountId, ONGOING).stream()
        .map(BookingJpaEntity::toDomain)
        .toList();
  }

  @Override
  public boolean existsActiveByAccount(UUID accountId) {
    return repository.existsByAccountIdAndState(accountId, BookingState.ACTIVE);
  }

  @Override
  public List<Booking> findReservedStartingBefore(Instant at) {
    return repository.findByStateAndPlannedStartBefore(BookingState.RESERVED, at).stream()
        .map(BookingJpaEntity::toDomain)
        .toList();
  }

  /** At most one, by uk_bookings_ongoing_vehicle (BR3). */
  @Override
  public Optional<Booking> findReservedOfVehicle(UUID vehicleId) {
    return repository
        .findByVehicleIdAndState(vehicleId, BookingState.RESERVED)
        .map(BookingJpaEntity::toDomain);
  }

  @Override
  public List<Booking> findByAccount(UUID accountId) {
    return repository.findByAccountIdOrderByPlannedStartDesc(accountId).stream()
        .map(BookingJpaEntity::toDomain)
        .toList();
  }

  @Override
  public ResultPage<Booking> findPastByAccount(UUID accountId, int page, int size) {
    Page<BookingJpaEntity> found =
        repository.findByAccountIdAndStateIn(
            accountId, PAST, PageRequest.of(page, size, LATEST_FIRST));
    return new ResultPage<>(
        found.getContent().stream().map(BookingJpaEntity::toDomain).toList(),
        page,
        size,
        found.getTotalElements());
  }

  @Override
  public List<Booking> findStartedBetween(Instant from, Instant to) {
    return repository.findByStartedAtGreaterThanEqualAndStartedAtLessThan(from, to).stream()
        .map(BookingJpaEntity::toDomain)
        .toList();
  }
}
