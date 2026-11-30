package pt.ua.deti.tqs.p11.adapter.in.web.booking;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.deti.tqs.p11.adapter.in.web.InvalidFieldException;
import pt.ua.deti.tqs.p11.application.booking.TouristDashboardUseCase;

/**
 * The tourist's dashboard (US07). Always the caller's own bookings: the account is the subject of
 * the access token and the path has no id to change (BR23). END_USER and ADMIN may call it
 * (SecurityConfiguration and the access matrix); an ADMIN gets their own bookings.
 */
@RestController
@Tag(name = "Bookings")
class TouristDashboardController {

  static final int DEFAULT_PAGE_SIZE = 10;

  private final TouristDashboardUseCase dashboards;

  TouristDashboardController(TouristDashboardUseCase dashboards) {
    this.dashboards = dashboards;
  }

  @GetMapping("/users/me/bookings")
  @Operation(
      summary = "The caller's dashboard: ongoing bookings and a page of the past ones",
      description =
          "US07. ongoing: the Active and Reserved bookings, with the vehicle, the start hub and,"
              + " for an Active ride, elapsedSeconds. past: one page of the Completed, Cancelled"
              + " and Expired bookings, latest first, with the hubs, lateMinutes and"
              + " overtimeCharge (BR12), cancelReason (TOURIST or VEHICLE_FAULT, BR18) and the"
              + " deposit as recorded by the gateway: HELD, CAPTURED or RELEASED, with what was"
              + " captured and released (BR13); total is the amount captured.")
  @ApiResponse(responseCode = "200", description = "The dashboard; empty lists if no bookings")
  @ApiResponse(
      responseCode = "400",
      description = "page: below 0; size: not from 1 to " + TouristDashboardUseCase.MAX_PAGE_SIZE)
  TouristDashboardResponse dashboard(
      @Parameter(description = "Page of past bookings, from 0") @RequestParam(defaultValue = "0")
          int page,
      @Parameter(description = "Past bookings per page, from 1 to 50")
          @RequestParam(defaultValue = "" + DEFAULT_PAGE_SIZE)
          int size,
      Authentication caller) {
    if (page < 0) {
      throw new InvalidFieldException("page", "must be 0 or more");
    }
    if (size < 1 || size > TouristDashboardUseCase.MAX_PAGE_SIZE) {
      throw new InvalidFieldException(
          "size", "must be from 1 to %d".formatted(TouristDashboardUseCase.MAX_PAGE_SIZE));
    }
    UUID account = UUID.fromString(caller.getName());
    return TouristDashboardResponse.from(dashboards.dashboardOf(account, page, size));
  }
}
