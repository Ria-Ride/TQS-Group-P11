package pt.ua.deti.tqs.p11.adapter.in.web.booking;

import java.util.List;
import pt.ua.deti.tqs.p11.application.ResultPage;
import pt.ua.deti.tqs.p11.application.booking.DashboardBooking;
import pt.ua.deti.tqs.p11.application.booking.TouristDashboard;

/**
 * The tourist's dashboard (US07): the ongoing bookings (Active and Reserved, earliest planned start
 * first) and one page of the past ones (Completed, Cancelled and Expired, latest planned start
 * first). Pages are counted from 0.
 */
record TouristDashboardResponse(List<DashboardBookingResponse> ongoing, PastUses past) {

  record PastUses(
      List<DashboardBookingResponse> items, int page, int size, long totalItems, int totalPages) {

    static PastUses from(ResultPage<DashboardBooking> page) {
      return new PastUses(
          page.items().stream().map(DashboardBookingResponse::from).toList(),
          page.page(),
          page.size(),
          page.totalItems(),
          page.totalPages());
    }
  }

  static TouristDashboardResponse from(TouristDashboard dashboard) {
    return new TouristDashboardResponse(
        dashboard.ongoing().stream().map(DashboardBookingResponse::from).toList(),
        PastUses.from(dashboard.past()));
  }
}
