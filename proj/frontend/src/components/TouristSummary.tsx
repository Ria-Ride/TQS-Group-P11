import { useState } from "react";
import { useTranslation } from "react-i18next";
import { Link, useNavigate } from "react-router";
import { loadDashboard, type DashboardBooking } from "../api/bookings";
import { listHubs, type Hub } from "../api/fleet";
import { listPasses, listPassTypes, type Pass } from "../api/passes";
import { formatWhen } from "../i18n/format";
import { BOOKING_TONES, Chip } from "./Chip";
import { Detail } from "./Detail";
import { HubMap } from "./HubMap";
import { Icon } from "./Icon";
import { useLoaded } from "./useLoaded";

const loadOngoing = async (token: string) => (await loadDashboard(token, 0)).ongoing;

function isValidAt(pass: Pass, now: number): boolean {
  return new Date(pass.validFrom).getTime() <= now && now < new Date(pass.validTo).getTime();
}

function searchAt(hubId: string): string {
  return `/vehicles/search?${new URLSearchParams({ hub: hubId })}`;
}

/** The tourist's home page: rides in progress or booked, the pass in use and the hubs. */
export function TouristSummary({ token }: { token: string }) {
  const [now] = useState(() => Date.now());
  const ongoing = useLoaded(loadOngoing, token) ?? [];
  const passes = useLoaded(listPasses, token) ?? [];
  const hubs = useLoaded(listHubs, token) ?? [];
  const pass = passes.find((candidate) => isValidAt(candidate, now));

  return (
    <div className="home-live">
      {(ongoing.length > 0 || pass !== undefined) && (
        <div className="home-mine">
          {ongoing.length > 0 && <Ongoing bookings={ongoing} />}
          {pass !== undefined && <CurrentPass pass={pass} token={token} />}
        </div>
      )}
      {hubs.length > 0 && <Hubs hubs={hubs} />}
    </div>
  );
}

function Ongoing({ bookings }: { bookings: DashboardBooking[] }) {
  const { t, i18n } = useTranslation();
  return (
    <section className="panel" aria-labelledby="home-now">
      <h2 id="home-now">{t("myRides.now")}</h2>
      <ul className="home-rides">
        {bookings.map((booking) => {
          const active = booking.state === "ACTIVE";
          return (
            <li key={booking.id}>
              <div className="home-ride-name">
                <Icon name={booking.vehicle.type === "E_BIKE" ? "bike" : "scooter"} />
                <Link to="/bookings">
                  {`${booking.vehicle.code} · ${t(`vehicleType.${booking.vehicle.type}`)}`}
                </Link>
                <Chip tone={BOOKING_TONES[booking.state]}>
                  {t(`myRides.state.${booking.state}`)}
                </Chip>
              </div>
              <dl className="details">
                <Detail term={t("common.fromHub")}>{booking.startHub.name}</Detail>
                <Detail term={t(active ? "common.plannedEnd" : "myRides.planned")}>
                  {formatWhen(active ? booking.plannedEnd : booking.plannedStart, i18n.language)}
                </Detail>
              </dl>
            </li>
          );
        })}
      </ul>
    </section>
  );
}

function CurrentPass({ pass, token }: { pass: Pass; token: string }) {
  const { t, i18n } = useTranslation();
  const types = useLoaded(listPassTypes, token) ?? [];
  const name = types.find((type) => type.id === pass.passTypeId)?.name ?? pass.passTypeCode;
  return (
    <section className="panel home-pass" aria-labelledby="home-pass">
      <h2 id="home-pass">{t("buyPass.yourPass")}</h2>
      <p className="issued-pass-name">{name}</p>
      <dl className="details">
        <Detail term={t("buyPass.validUntil")} wide>
          {formatWhen(pass.validTo, i18n.language)}
        </Detail>
      </dl>
    </section>
  );
}

function Hubs({ hubs }: { hubs: Hub[] }) {
  const { t } = useTranslation();
  const navigate = useNavigate();
  return (
    <section className="panel home-hubs" aria-labelledby="home-hubs">
      <h2 id="home-hubs">{t("home.hubs")}</h2>
      {hubs.length > 1 && (
        <HubMap hubs={hubs} selectedId="" onSelect={(hubId) => void navigate(searchAt(hubId))} />
      )}
      <ul className="hub-list">
        {hubs.map((hub) => (
          <li key={hub.id}>
            <Link to={searchAt(hub.id)}>{hub.name}</Link>
            <span>{t("home.vehicles", { count: hub.vehiclesAvailable })}</span>
          </li>
        ))}
      </ul>
    </section>
  );
}
