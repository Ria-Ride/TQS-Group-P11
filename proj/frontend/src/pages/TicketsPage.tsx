import { useCallback, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Navigate, useNavigate } from "react-router";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { listVehicles, type Vehicle } from "../api/fleet";
import { listOpenTickets, listTechnicians, type Technician, type Ticket } from "../api/maintenance";
import { clearSession, loadSession } from "../auth/session";
import { Page, PageStatus } from "../components/Page";
import { NewTicketForm } from "../components/NewTicketForm";
import { TableScroll } from "../components/TableScroll";
import { TicketRow } from "../components/TicketRow";

type PageState = "loading" | "forbidden" | "ready" | "error";

const MAINTENANCE_ROLES = ["OPERATOR", "ADMIN"];

interface Lists {
  tickets: Ticket[];
  vehicles: Vehicle[];
  technicians: Technician[];
}

/** Tickets, vehicles (for their codes) and technicians, loaded together. */
async function loadLists(token: string): Promise<Lists> {
  const [tickets, vehicles, technicians] = await Promise.all([
    listOpenTickets(token),
    listVehicles(token),
    listTechnicians(token),
  ]);
  return { tickets, vehicles, technicians };
}

/**
 * US10: the operator sees the open maintenance tickets, most urgent first, opens one by hand for a
 * fault the simulator cannot detect, and assigns field technicians. Hiding it from other roles is
 * only for the user; the API itself refuses them (BR23). After every change the lists are
 * reloaded, because a ticket also changes its vehicle (BR18).
 */
export function TicketsPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [session] = useState(loadSession);
  const [state, setState] = useState<PageState>("loading");
  const [lists, setLists] = useState<Lists>({ tickets: [], vehicles: [], technicians: [] });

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

  const refresh = useCallback(async () => {
    if (session === null) return;
    try {
      setLists(await loadLists(session.accessToken));
    } catch (failure) {
      handleFailure(failure);
    }
  }, [session, handleFailure]);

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
        if (!MAINTENANCE_ROLES.includes(profile.role)) {
          setState("forbidden");
          return;
        }
        const loaded = await loadLists(token);
        if (!active) return;
        setLists(loaded);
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

  const reload = () => void refresh();
  const codeOf = (vehicleId: string) =>
    lists.vehicles.find((vehicle) => vehicle.id === vehicleId)?.code ?? vehicleId;

  return (
    <Page title={t("tickets.title")} live>
      <PageStatus state={state} loading={t("tickets.loading")} />
      {state === "ready" && (
        <>
          <div className="panel panel-table">
            <h2 id="tickets-title">{t("staff.openTickets")}</h2>
            {lists.tickets.length === 0 && <p className="muted">{t("staff.noOpenTickets")}</p>}
            {lists.technicians.length === 0 && (
              <p className="muted">{t("tickets.noTechnicians")}</p>
            )}
            <TableScroll label={t("staff.openTickets")}>
              <table className="fleet-table ticket-table" aria-labelledby="tickets-title">
                <thead>
                  <tr>
                    <th scope="col">{t("staff.vehicle")}</th>
                    <th scope="col">{t("staff.fault")}</th>
                    <th scope="col">{t("tickets.openedBy")}</th>
                    <th scope="col">{t("staff.state")}</th>
                    <th scope="col">{t("staff.deadline")}</th>
                    <th scope="col">{t("staff.technician")}</th>
                    <th scope="col">{t("tickets.assign")}</th>
                  </tr>
                </thead>
                <tbody>
                  {lists.tickets.map((ticket) => (
                    <TicketRow
                      key={ticket.id}
                      ticket={ticket}
                      vehicleCode={codeOf(ticket.vehicleId)}
                      technicians={lists.technicians}
                      token={session.accessToken}
                      onChanged={reload}
                    />
                  ))}
                </tbody>
              </table>
            </TableScroll>
          </div>
          <NewTicketForm vehicles={lists.vehicles} token={session.accessToken} onCreated={reload} />
        </>
      )}
    </Page>
  );
}
