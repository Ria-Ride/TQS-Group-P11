package pt.ua.deti.tqs.p11.domain.kpi;

/** BR22: an availability target outside 0.0 to 100.0, with more than one decimal, or missing. */
public class InvalidServiceLevelException extends RuntimeException {

  public InvalidServiceLevelException(String message) {
    super(message);
  }
}
