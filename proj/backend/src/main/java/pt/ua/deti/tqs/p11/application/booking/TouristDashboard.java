package pt.ua.deti.tqs.p11.application.booking;

import java.util.List;
import java.util.Objects;
import pt.ua.deti.tqs.p11.application.ResultPage;

/**
 * US07: what a tourist follows on their dashboard.
 *
 * @param ongoing the Active and Reserved bookings, earliest planned start first
 * @param past one page of the Completed, Cancelled and Expired ones, latest planned start first
 */
public record TouristDashboard(List<DashboardBooking> ongoing, ResultPage<DashboardBooking> past) {

  public TouristDashboard {
    ongoing = List.copyOf(Objects.requireNonNull(ongoing, "ongoing"));
    Objects.requireNonNull(past, "past");
  }
}
