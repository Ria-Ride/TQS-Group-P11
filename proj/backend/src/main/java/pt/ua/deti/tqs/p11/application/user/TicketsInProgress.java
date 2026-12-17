package pt.ua.deti.tqs.p11.application.user;

import java.util.UUID;

/**
 * Port: whether a technician has maintenance tickets in progress (KAN-2396). Owned by the accounts
 * and implemented for Maintenance (US10), so the accounts do not depend on Maintenance.
 */
public interface TicketsInProgress {

  boolean existFor(UUID technicianId);
}
