package pt.ua.deti.tqs.p11.adapter.in.web.kpi;

import java.math.BigDecimal;
import pt.ua.deti.tqs.p11.domain.kpi.ServiceLevel;

/** The service level (US15): the availability target, in percent. */
record ServiceLevelResponse(BigDecimal availabilityTarget) {

  static ServiceLevelResponse from(ServiceLevel serviceLevel) {
    return new ServiceLevelResponse(serviceLevel.availabilityTarget());
  }
}
