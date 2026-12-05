package pt.ua.deti.tqs.p11.adapter.in.web.kpi;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** The new availability target (US15, BR22). Its limits are checked by ServiceLevel. */
record ServiceLevelRequest(
    @Schema(
            description = "The availability target, in percent: 0.0 to 100.0, one decimal",
            example = "90.0")
        @NotNull
        BigDecimal availabilityTarget) {}
