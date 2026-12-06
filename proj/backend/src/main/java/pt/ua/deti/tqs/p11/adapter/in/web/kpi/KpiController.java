package pt.ua.deti.tqs.p11.adapter.in.web.kpi;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import pt.ua.deti.tqs.p11.application.kpi.ClientKpiUseCase;
import pt.ua.deti.tqs.p11.application.kpi.ServiceLevelUseCase;

@RestController
@Tag(name = "KPIs", description = "Business KPIs, technical metrics and the SLA (US15)")
class KpiController {

  private final ClientKpiUseCase kpis;
  private final ServiceLevelUseCase serviceLevel;

  KpiController(ClientKpiUseCase kpis, ServiceLevelUseCase serviceLevel) {
    this.kpis = kpis;
    this.serviceLevel = serviceLevel;
  }

  @GetMapping("/kpis")
  @Operation(
      summary = "The business KPIs of a period",
      description =
          "For UTC days from..to, both included (default: the last 7 days): availability and"
              + " utilization per hub from the state history, and whether each hub is below the"
              + " availability target (BR22); uses started per day; the average time to repair of"
              + " the tickets closed in the period. With hubId, only that hub.")
  @ApiResponse(responseCode = "200", description = "The KPIs")
  @ApiResponse(
      responseCode = "400",
      description = "Only one date, from after to, or a period longer than 366 days")
  @ApiResponse(responseCode = "403", description = "The caller is not a client manager (BR23)")
  @ApiResponse(responseCode = "404", description = "The hub does not exist")
  BusinessKpiResponse business(
      @Parameter(description = "First day, e.g. 2026-11-10")
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate from,
      @Parameter(description = "Last day, included")
          @RequestParam(required = false)
          @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate to,
      @Parameter(description = "Only this hub") @RequestParam(required = false) UUID hubId) {
    return BusinessKpiResponse.from(kpis.business(from, to, hubId));
  }

  @GetMapping("/kpis/technical")
  @Operation(
      summary = "The technical metrics against the SLOs",
      description =
          "API latency (p95, last minutes), error rate (5xx share since start-up) and telemetry"
              + " lag (p95, last minutes), each with its SLO and whether it is met.")
  @ApiResponse(responseCode = "200", description = "The metrics")
  @ApiResponse(responseCode = "403", description = "The caller is not a client manager (BR23)")
  TechnicalKpiResponse technical() {
    return TechnicalKpiResponse.from(kpis.technical());
  }

  @GetMapping("/service-level")
  @Operation(summary = "The service level: the availability target of the SLA (BR22)")
  @ApiResponse(responseCode = "200", description = "The service level")
  @ApiResponse(responseCode = "403", description = "The caller is not a client manager (BR23)")
  ServiceLevelResponse serviceLevel() {
    return ServiceLevelResponse.from(serviceLevel.current());
  }

  @PutMapping("/service-level")
  @Operation(summary = "Change the availability target of the SLA (BR22)")
  @ApiResponse(responseCode = "200", description = "The new service level")
  @ApiResponse(
      responseCode = "400",
      description = "The target is outside 0.0 to 100.0 or has more than one decimal")
  @ApiResponse(responseCode = "403", description = "The caller is not a client manager (BR23)")
  ServiceLevelResponse changeServiceLevel(@Valid @RequestBody ServiceLevelRequest request) {
    return ServiceLevelResponse.from(serviceLevel.change(request.availabilityTarget()));
  }
}
