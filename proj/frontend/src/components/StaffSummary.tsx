import type { ReactNode } from "react";
import { useTranslation } from "react-i18next";
import type { UserProfile } from "../api/auth";
import { getFleetOverview, type FleetOverview } from "../api/fleet";
import { getBusinessKpis } from "../api/kpis";
import { listMyTickets, listOpenTickets } from "../api/maintenance";
import { Bar } from "./Bar";
import { useLoaded } from "./useLoaded";

/** Without dates the API gives the last 7 days. */
const lastWeek = (token: string) => getBusinessKpis({}, token);

function vehiclesInService(fleet: FleetOverview): number {
  const all = Object.values(fleet.vehiclesByState).reduce((sum, count) => sum + count, 0);
  return all - fleet.vehiclesByState.RETIRED;
}

/** The figures of today on a staff member's home page: only those their role may read (BR23). */
export function StaffSummary({ profile, token }: { profile: UserProfile; token: string }) {
  const admin = profile.role === "ADMIN";
  return (
    <>
      {profile.fieldTechnician === true && <TechnicianFigures token={token} />}
      {(admin || profile.role === "OPERATOR") && <FleetFigures token={token} />}
      {(admin || profile.role === "CLIENT_MANAGER") && <ServiceFigures token={token} />}
    </>
  );
}

function Figure({ term, children }: { term: string; children: ReactNode }) {
  return (
    <div>
      <dt>{term}</dt>
      <dd>{children}</dd>
    </div>
  );
}

function TechnicianFigures({ token }: { token: string }) {
  const { t } = useTranslation();
  const tickets = useLoaded(listMyTickets, token);
  if (tickets === null) return null;
  return (
    <dl className="panel figures">
      <Figure term={t("home.assignedToYou")}>{tickets.length}</Figure>
    </dl>
  );
}

function FleetFigures({ token }: { token: string }) {
  const { t } = useTranslation();
  const fleet = useLoaded(getFleetOverview, token);
  const tickets = useLoaded(listOpenTickets, token);
  if (fleet === null || tickets === null) return null;
  const available = fleet.vehiclesByState.AVAILABLE;
  const inService = vehiclesInService(fleet);
  return (
    <dl className="panel figures">
      <Figure term={t("home.vehiclesAvailable")}>
        {available} / {inService}
        <Bar value={available} max={inService} />
      </Figure>
      <Figure term={t("home.nearlyEmptyHubs")}>
        {fleet.hubs.filter((hub) => hub.nearlyEmpty).length}
      </Figure>
      <Figure term={t("home.openTickets")}>{tickets.length}</Figure>
      <Figure term={t("home.lateTickets")}>
        {tickets.filter((ticket) => ticket.breached).length}
      </Figure>
    </dl>
  );
}

function ServiceFigures({ token }: { token: string }) {
  const { t } = useTranslation();
  const kpis = useLoaded(lastWeek, token);
  if (kpis === null) return null;
  const { availability } = kpis.fleet;
  return (
    <dl className="panel figures">
      <Figure term={t("home.availability")}>
        {availability === null ? "—" : `${availability.toFixed(1)} %`}
        {availability !== null && (
          <Bar
            value={availability}
            max={100}
            target={kpis.availabilityTarget}
            tone={availability < kpis.availabilityTarget ? "warn" : "plain"}
          />
        )}
      </Figure>
      <Figure term={t("home.rides")}>
        {kpis.usesPerDay.reduce((sum, { uses }) => sum + uses, 0)}
      </Figure>
    </dl>
  );
}
