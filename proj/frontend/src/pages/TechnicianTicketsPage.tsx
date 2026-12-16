import { useCallback, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Navigate, useNavigate } from "react-router";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { listMyTickets, type TechnicianTicket } from "../api/maintenance";
import { clearSession, loadSession } from "../auth/session";
import { Page, PageStatus } from "../components/Page";
import { TableScroll } from "../components/TableScroll";
import { TechnicianTicketRow } from "../components/TechnicianTicketRow";

type PageState = "loading" | "forbidden" | "ready" | "error";

/**
 * US11: a field technician sees their open tickets, most urgent first, with where each vehicle
 * is, starts the work and closes the ticket with a record of the work done. Only an OPERATOR who
 * is a field technician gets in; hiding it from others is only for the user, the API refuses
 * someone else's ticket (BR20, BR23). After every change the list is reloaded: a closed ticket
 * leaves it.
 */
export function TechnicianTicketsPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [session] = useState(loadSession);
  const [state, setState] = useState<PageState>("loading");
  const [tickets, setTickets] = useState<TechnicianTicket[]>([]);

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
      setTickets(await listMyTickets(session.accessToken));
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
        if (profile.role !== "OPERATOR" || profile.fieldTechnician !== true) {
          setState("forbidden");
          return;
        }
        const loaded = await listMyTickets(token);
        if (!active) return;
        setTickets(loaded);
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

  return (
    <Page title={t("technician.title")} live>
      <PageStatus state={state} loading={t("technician.loading")} />
      {state === "ready" && (
        <>
          <div className="panel panel-table">
            <h2 id="my-tickets-title" className="visually-hidden">
              {t("technician.title")}
            </h2>
            {tickets.length === 0 && <p className="muted">{t("technician.none")}</p>}
            <TableScroll label={t("technician.title")}>
              <table className="fleet-table" aria-labelledby="my-tickets-title">
                <thead>
                  <tr>
                    <th scope="col">{t("staff.vehicle")}</th>
                    <th scope="col">{t("staff.fault")}</th>
                    <th scope="col">{t("technician.where")}</th>
                    <th scope="col">{t("staff.deadline")}</th>
                    <th scope="col">{t("staff.state")}</th>
                    <th scope="col">{t("technician.work")}</th>
                  </tr>
                </thead>
                <tbody>
                  {tickets.map((ticket) => (
                    <TechnicianTicketRow
                      key={ticket.id}
                      ticket={ticket}
                      token={session.accessToken}
                      onChanged={reload}
                    />
                  ))}
                </tbody>
              </table>
            </TableScroll>
          </div>
        </>
      )}
    </Page>
  );
}
