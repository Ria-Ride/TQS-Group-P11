package pt.ua.deti.tqs.p11.application.user;

/**
 * KAN-2397: only the tourist can end their ride (US06), so the account stays an active tourist
 * until the ride is over; otherwise the vehicle stays In use and the deposit held.
 */
public class TouristHasRideInProgressException extends RuntimeException {

  public TouristHasRideInProgressException() {
    super("The tourist has a ride in progress and must end it first");
  }
}
