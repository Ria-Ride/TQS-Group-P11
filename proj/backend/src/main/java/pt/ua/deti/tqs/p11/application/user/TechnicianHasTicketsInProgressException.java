package pt.ua.deti.tqs.p11.application.user;

/**
 * BR20: only the assigned technician can close a ticket in progress, so the account stays a
 * technician until its tickets are closed.
 */
public class TechnicianHasTicketsInProgressException extends RuntimeException {

  public TechnicianHasTicketsInProgressException() {
    super("The technician has tickets in progress and must close them first");
  }
}
