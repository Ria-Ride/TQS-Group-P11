import { useCallback, useEffect, useState } from "react";
import { Link, Navigate, useNavigate } from "react-router";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import {
  getFleetOverview,
  listVehicles,
  type FleetOverview,
  type HubStatus,
  type Vehicle,
  type VehicleState,
} from "../api/fleet";
import { listOpenTickets, listTechnicians, type Technician, type Ticket } from "../api/maintenance";
import { clearSession, loadSession } from "../auth/session";
import { Bar } from "../components/Bar";
import { Chip, TICKET_TONES } from "../components/Chip";
import { Page, PageStatus } from "../components/Page";
import { TableScroll } from "../components/TableScroll";
import { STATE_LABELS } from "./fleetLabels";
import { TICKET_STATE_LABELS } from "./ticketLabels";

type PageState = "loading" | "forbidden" | "ready" | "error";

const DASHBOARD_ROLES = ["OPERATOR", "ADMIN"];

/** The vehicle lifecycle order (Product Specs 3.3), the same on every visit. */
const LIFECYCLE: VehicleState[] = [
  "DEACTIVATED",
  "AVAILABLE",
  "RESERVED",
  "IN_USE",
  "MAINTENANCE",
  "IN_TRANSIT",
  "RETIRED",
];

interface Dashboard {
  fleet: FleetOverview;
  tickets: Ticket[];
  vehicles: Vehicle[];
  technicians: Technician[];
}

/** The fleet status, the open tickets, and the vehicles and technicians that name them. */
async function loadDashboard(token: string): Promise<Dashboard> {
  const [fleet, tickets, vehicles, technicians] = await Promise.all([
    getFleetOverview(token),
    listOpenTickets(token),
    listVehicles(token),
    listTechnicians(token),
  ]);
  return { fleet, tickets, vehicles, technicians };
}

/**
 * US12: the operator's morning fleet check in one view: vehicles per state, each hub with nearly
 * empty (BR24) and full (BR14) ones marked, and the open tickets, late ones marked (BR19). It only
 * reads; tickets are assigned on the maintenance page (US10). Hiding it from other roles is only
 * for the user; the API itself refuses them (BR23).
 */
export function OperatorDashboardPage() {
  const navigate = useNavigate();
  const [session] = useState(loadSession);
  const [state, setState] = useState<PageState>("loading");
  const [dashboard, setDashboard] = useState<Dashboard | null>(null);

  const handleFailure = useCallback(
    (failure: unknown) => {
      if (failure instanceof ApiError && failure.status === 401) {
        clearSession(); // expired, invalid or deactivated
        navigate("/login", { replace: true });
      } else if (failure instanceof ApiError && failure.status === 403) {
        setState("forbidden");
      } else {
        setState("error");
      }
    },
    [navigate],
  );

  useEffect(() => {
    if (session === null) {
      return;
    }
    // Ignore a late answer if the page was left meanwhile.
    let active = true;
    async function load(token: string, userId: string) {
      try {
        const profile = await getProfile(userId, token);
        if (!active) return;
        if (!DASHBOARD_ROLES.includes(profile.role)) {
          setState("forbidden");
          return;
        }
        const loaded = await loadDashboard(token);
        if (!active) return;
        setDashboard(loaded);
        setState("ready");
      } catch (failure: unknown) {
        if (active) handleFailure(failure);
      }
    }
    void load(session.accessToken, session.userId);
    return () => {
      active = false;
    };
  }, [session, handleFailure]);

  if (session === null) {
    return <Navigate to="/login" replace />;
  }

  return (
    <Page title="Operator dashboard" live>
      <PageStatus state={state} loading="Loading the dashboard…" />
      {state === "ready" && dashboard !== null && (
        <>
          <FleetStatus fleet={dashboard.fleet} />
          <OpenTickets dashboard={dashboard} />
        </>
      )}
    </Page>
  );
}

/** The fleet as one bar, from ready to ride to out of service. Retired vehicles are left out. */
const BAR_ORDER = [
  "AVAILABLE",
  "RESERVED",
  "IN_USE",
  "IN_TRANSIT",
  "MAINTENANCE",
  "DEACTIVATED",
] as const;

function FleetStatus({ fleet }: { fleet: FleetOverview }) {
  const count = (vehicleState: VehicleState) => fleet.vehiclesByState[vehicleState] ?? 0;
  const total = BAR_ORDER.reduce((sum, vehicleState) => sum + count(vehicleState), 0);
  return (
    <div className="fleet-status">
      <div className="panel">
        <h2 id="states-title">Vehicles per state</h2>
        <div className="fleet-states">
          <div>
            <p className="headline">
              <strong>{count("AVAILABLE")}</strong> of {total} available
            </p>
            {/* The table below is its legend and holds the same numbers. */}
            <div className="fleet-bar" aria-hidden="true">
              {BAR_ORDER.filter((vehicleState) => count(vehicleState) > 0).map((vehicleState) => (
                <span
                  key={vehicleState}
                  className={`state-${vehicleState}`}
                  style={{ flexGrow: count(vehicleState) }}
                  title={`${STATE_LABELS[vehicleState]}: ${count(vehicleState)}`}
                />
              ))}
            </div>
          </div>
          <TableScroll label="Vehicles per state">
            <table className="fleet-table state-table" aria-labelledby="states-title">
              <thead>
                <tr>
                  <th scope="col">State</th>
                  <th scope="col">Vehicles</th>
                </tr>
              </thead>
              <tbody>
                {LIFECYCLE.map((vehicleState) => (
                  <tr key={vehicleState}>
                    <td>
                      <span className={`swatch state-${vehicleState}`} aria-hidden="true" />
                      {STATE_LABELS[vehicleState]}
                    </td>
                    <td>{count(vehicleState)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
        </div>
      </div>
      <div className="panel panel-table">
        <h2 id="hubs-title">Hubs</h2>
        {fleet.hubs.length === 0 && <p className="muted">No hubs yet.</p>}
        <TableScroll label="Hubs">
          <table className="fleet-table" aria-labelledby="hubs-title">
            <thead>
              <tr>
                <th scope="col">Code</th>
                <th scope="col">Name</th>
                <th scope="col">Vehicles</th>
                <th scope="col">Available</th>
                <th scope="col">Reserved</th>
                <th scope="col">Maintenance</th>
                <th scope="col">Deactivated</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {fleet.hubs.map((hub) => (
                <HubRow key={hub.id} hub={hub} />
              ))}
            </tbody>
          </table>
        </TableScroll>
      </div>
    </div>
  );
}

/** BR14, BR24: the flags are written out, so they do not rely on colour alone. */
function HubRow({ hub }: { hub: HubStatus }) {
  const count = (vehicleState: VehicleState) => hub.vehiclesByState[vehicleState] ?? 0;
  return (
    <tr>
      <td>{hub.code}</td>
      <td>{hub.name}</td>
      <td>
        {hub.vehiclesHeld} / {hub.capacity}
        <Bar value={hub.vehiclesHeld} max={hub.capacity} />
      </td>
      <td>{count("AVAILABLE")}</td>
      <td>{count("RESERVED")}</td>
      <td>{count("MAINTENANCE")}</td>
      <td>{count("DEACTIVATED")}</td>
      <td>
        {hub.nearlyEmpty && <Chip tone="warn">Nearly empty</Chip>}
        {hub.full && <Chip tone="bad">Full</Chip>}
      </td>
    </tr>
  );
}

function OpenTickets({ dashboard }: { dashboard: Dashboard }) {
  const codeOf = (vehicleId: string) =>
    dashboard.vehicles.find((vehicle) => vehicle.id === vehicleId)?.code ?? vehicleId;
  const technicianOf = (ticket: Ticket) => {
    if (ticket.technicianId === null) return "Not assigned";
    return dashboard.technicians.find((tech) => tech.id === ticket.technicianId)?.name ?? "—";
  };

  return (
    <div className="panel panel-table">
      <div className="panel-header">
        <h2 id="tickets-title">Open tickets</h2>
        <Link to="/operator/tickets">Manage tickets</Link>
      </div>
      {dashboard.tickets.length === 0 && <p className="muted">No open tickets.</p>}
      <TableScroll label="Open tickets">
        <table className="fleet-table" aria-labelledby="tickets-title">
          <thead>
            <tr>
              <th scope="col">Vehicle</th>
              <th scope="col">Fault</th>
              <th scope="col">State</th>
              <th scope="col">Deadline</th>
              <th scope="col">Technician</th>
            </tr>
          </thead>
          <tbody>
            {dashboard.tickets.map((ticket) => (
              <tr key={ticket.id}>
                <td>{codeOf(ticket.vehicleId)}</td>
                <td>{ticket.faultCode}</td>
                <td>
                  <Chip tone={TICKET_TONES[ticket.state]}>{TICKET_STATE_LABELS[ticket.state]}</Chip>
                </td>
                <td>
                  <time dateTime={ticket.slaDeadline}>
                    {new Date(ticket.slaDeadline).toLocaleString()}
                  </time>
                  {ticket.breached && <Chip tone="bad">Late</Chip>}
                </td>
                <td>{technicianOf(ticket)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </TableScroll>
    </div>
  );
}
