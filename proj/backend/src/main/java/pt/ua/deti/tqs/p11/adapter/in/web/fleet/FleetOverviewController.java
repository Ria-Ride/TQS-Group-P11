package pt.ua.deti.tqs.p11.adapter.in.web.fleet;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.deti.tqs.p11.application.fleet.FleetOverviewUseCase;

/**
 * The fleet status of the operator dashboard (US12); its open tickets are GET /tickets (US10). Only
 * operators and admins may call it (SecurityConfiguration and the access matrix, BR23). The counts
 * and the rules are in the use case and the domain; this class only maps HTTP to them.
 */
@RestController
@Tag(name = "Fleet status", description = "The fleet status of the operator dashboard (US12)")
class FleetOverviewController {

  private final FleetOverviewUseCase overview;

  FleetOverviewController(FleetOverviewUseCase overview) {
    this.overview = overview;
  }

  @GetMapping("/fleet/overview")
  @Operation(
      summary = "The fleet status for the operator's morning check",
      description =
          "How many vehicles are in each state across the fleet, in lifecycle order, and for each"
              + " hub (by code) the vehicles it holds per state. A hub is full when it holds as"
              + " many vehicles as its capacity (BR14), and nearly empty when its Available"
              + " vehicles are at most 20 % of its capacity (BR24); both can be true.")
  @ApiResponse(responseCode = "200", description = "The fleet status")
  @ApiResponse(responseCode = "403", description = "The caller is not an operator (BR23)")
  FleetOverviewResponse overview() {
    return FleetOverviewResponse.from(overview.overview());
  }
}
