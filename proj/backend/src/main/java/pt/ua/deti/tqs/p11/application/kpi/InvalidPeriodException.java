package pt.ua.deti.tqs.p11.application.kpi;

/** US15: a KPI period with only one end, an end before its start, or longer than a year. */
public class InvalidPeriodException extends RuntimeException {

  public InvalidPeriodException(String message) {
    super(message);
  }
}
