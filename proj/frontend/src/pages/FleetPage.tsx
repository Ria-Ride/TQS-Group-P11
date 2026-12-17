import { useCallback, useEffect, useState } from "react";
import { useTranslation } from "react-i18next";
import { Navigate, useNavigate } from "react-router";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { listHubs, listVehicles, type Hub, type Vehicle } from "../api/fleet";
import { clearSession, loadSession } from "../auth/session";
import { HubRow } from "../components/HubRow";
import { Page, PageStatus } from "../components/Page";
import { NewHubForm } from "../components/NewHubForm";
import { NewVehicleForm } from "../components/NewVehicleForm";
import { TableScroll } from "../components/TableScroll";
import { VehicleRow } from "../components/VehicleRow";

type PageState = "loading" | "forbidden" | "ready" | "error";

const FLEET_ROLES = ["OPERATOR", "ADMIN"];

/**
 * US08: the operator registers hubs and vehicles and manages the vehicle lifecycle. Hiding it from
 * other roles is only for the user; the API itself refuses them (BR23). After every change both
 * lists are reloaded, because one change can affect both (a move frees a slot in a hub).
 */
export function FleetPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const [session] = useState(loadSession);
  const [state, setState] = useState<PageState>("loading");
  const [hubs, setHubs] = useState<Hub[]>([]);
  const [vehicles, setVehicles] = useState<Vehicle[]>([]);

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
      const [loadedHubs, loadedVehicles] = await Promise.all([
        listHubs(session.accessToken),
        listVehicles(session.accessToken),
      ]);
      setHubs(loadedHubs);
      setVehicles(loadedVehicles);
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
        if (!FLEET_ROLES.includes(profile.role)) {
          setState("forbidden");
          return;
        }
        const [loadedHubs, loadedVehicles] = await Promise.all([
          listHubs(token),
          listVehicles(token),
        ]);
        if (!active) return;
        setHubs(loadedHubs);
        setVehicles(loadedVehicles);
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
    <Page title={t("fleet.title")} live>
      <PageStatus state={state} loading={t("fleet.loading")} />
      {state === "ready" && (
        <>
          <div className="with-form">
            <div className="panel panel-table">
              <h2 id="hubs-title">{t("staff.hubs")}</h2>
              {hubs.length === 0 && <p className="muted">{t("staff.noHubs")}</p>}
              <TableScroll label={t("staff.hubs")}>
                <table className="fleet-table" aria-labelledby="hubs-title">
                  <thead>
                    <tr>
                      <th scope="col">{t("staff.code")}</th>
                      <th scope="col">{t("staff.name")}</th>
                      <th scope="col">{t("staff.vehicles")}</th>
                      <th scope="col">{t("staff.capacity")}</th>
                    </tr>
                  </thead>
                  <tbody>
                    {hubs.map((hub) => (
                      <HubRow
                        key={hub.id}
                        hub={hub}
                        token={session.accessToken}
                        onChanged={reload}
                      />
                    ))}
                  </tbody>
                </table>
              </TableScroll>
            </div>
            <NewHubForm token={session.accessToken} onCreated={reload} />
          </div>

          <NewVehicleForm hubs={hubs} token={session.accessToken} onCreated={reload} />
          <div className="panel panel-table">
            <h2 id="vehicles-title">{t("staff.vehicles")}</h2>
            {vehicles.length === 0 && <p className="muted">{t("fleet.noVehicles")}</p>}
            <TableScroll label={t("staff.vehicles")}>
              <table className="fleet-table vehicle-table" aria-labelledby="vehicles-title">
                <thead>
                  <tr>
                    <th scope="col">{t("staff.code")}</th>
                    <th scope="col">{t("staff.type")}</th>
                    <th scope="col">{t("staff.state")}</th>
                    <th scope="col">{t("staff.hub")}</th>
                    <th scope="col">{t("staff.actions")}</th>
                  </tr>
                </thead>
                <tbody>
                  {vehicles.map((vehicle) => (
                    <VehicleRow
                      key={vehicle.id}
                      vehicle={vehicle}
                      hubs={hubs}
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
