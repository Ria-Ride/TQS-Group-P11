import { useCallback, useEffect, useState } from "react";
import type { TFunction } from "i18next";
import { useTranslation } from "react-i18next";
import { Link, Navigate, useNavigate } from "react-router";
import {
  cancelBooking,
  endRide,
  loadDashboard,
  nearbyHubsOf,
  startBooking,
  type DashboardBooking,
  type HubSummary,
  type NearbyHub,
  type TouristDashboard,
} from "../api/bookings";
import { ApiError } from "../api/client";
import { listHubs, type Hub } from "../api/fleet";
import { clearSession, loadSession } from "../auth/session";
import { BOOKING_TONES, Chip } from "../components/Chip";
import { Detail } from "../components/Detail";
import { Icon } from "../components/Icon";
import { Page } from "../components/Page";
import { formatWhen } from "../i18n/format";
import { formatElapsed } from "./dashboardLabels";
import { hubLabel } from "./fleetLabels";

type PageState = "loading" | "ready" | "error";

/** The elapsed time of the active ride moves on every second. */
const CLOCK_TICK_MS = 1_000;

function hubName(hub: HubSummary): string {
  return `${hub.code} · ${hub.name}`;
}

/** BR7: a Reserved booking can be started from its planned start to the end of its window. */
function inStartWindow(booking: DashboardBooking, now: number): boolean {
  if (booking.state !== "RESERVED" || booking.startWindowEndsAt === null) return false;
  return (
    now >= new Date(booking.plannedStart).getTime() &&
    now <= new Date(booking.startWindowEndsAt).getTime()
  );
}

/** A refused start or cancel, in words for tourists. */
function actionError(failure: unknown, t: TFunction): string {
  if (failure instanceof ApiError && failure.status === 409) {
    const reason = failure.fieldErrors.booking;
    return reason === "cannot be started before its planned start"
      ? t("myRides.tooEarly")
      : t("myRides.noLonger");
  }
  return t("common.genericError");
}

/** A refused end of a ride (US06), in words for tourists; the ride goes on in every case. */
function endError(failure: unknown, t: TFunction): string {
  if (!(failure instanceof ApiError)) return t("common.genericError");
  if (failure.status === 504) return t("myRides.noAnswer");
  const fields = failure.fieldErrors;
  if ("hubId" in fields && failure.status === 409) return t("myRides.hubFull");
  if ("vehicleId" in fields) return t("myRides.notLocked");
  if ("booking" in fields) return t("myRides.notActive");
  return t("common.genericError");
}

/** The history loaded so far: the pages shown, one after the other. */
interface History {
  items: DashboardBooking[];
  page: number;
  totalPages: number;
}

/**
 * US07: the tourist's rides. "Now" has the active ride (vehicle, start hub, elapsed time going on
 * in the browser from what the API measured) and the reservations to come; "History" has the past
 * uses, latest first, with their period, hubs and charges exactly as the API sends them, and loads
 * more on request. After any action the whole dashboard is read again, so a ride that ended shows
 * its deposit as the payments table recorded it.
 *
 * US05: a Reserved booking can be started in its window (BR7) or cancelled (BR13). US06: an Active
 * ride is ended at a hub; a full hub's nearby hubs with room are offered as one-click ends (BR14,
 * BR15).
 */
export function MyBookingsPage() {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const [session] = useState(loadSession);
  const [state, setState] = useState<PageState>("loading");
  const [ongoing, setOngoing] = useState<DashboardBooking[]>([]);
  const [history, setHistory] = useState<History>({ items: [], page: 0, totalPages: 0 });
  const [loadedAt, setLoadedAt] = useState(() => Date.now());
  const [now, setNow] = useState(() => Date.now());
  const [loadingMore, setLoadingMore] = useState(false);
  const [busy, setBusy] = useState<string | null>(null);
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [hubs, setHubs] = useState<Hub[]>([]);
  const [endHub, setEndHub] = useState<Record<string, string>>({});
  const [nearby, setNearby] = useState<Record<string, NearbyHub[]>>({});

  const token = session?.accessToken ?? null;

  const logInAgain = useCallback(() => {
    clearSession();
    navigate("/login", { replace: true });
  }, [navigate]);

  const show = useCallback((dashboard: TouristDashboard) => {
    setOngoing(dashboard.ongoing);
    setHistory({
      items: dashboard.past.items,
      page: dashboard.past.page,
      totalPages: dashboard.past.totalPages,
    });
    setLoadedAt(Date.now());
    setNow(Date.now());
    setState("ready");
  }, []);

  /** Reads the dashboard again from its first page. */
  const reload = useCallback(async () => {
    if (token === null) return;
    try {
      show(await loadDashboard(token, 0));
    } catch (failure: unknown) {
      if (failure instanceof ApiError && failure.status === 401) {
        logInAgain();
      } else {
        setState("error");
      }
    }
  }, [token, show, logInAgain]);

  useEffect(() => {
    if (token === null) return;
    let active = true;
    loadDashboard(token, 0)
      .then((dashboard) => {
        if (active) show(dashboard);
      })
      .catch((failure: unknown) => {
        if (!active) return;
        if (failure instanceof ApiError && failure.status === 401) {
          logInAgain();
        } else {
          setState("error");
        }
      });
    return () => {
      active = false;
    };
  }, [token, show, logInAgain]);

  // The hubs a ride can end at. Without them only the suggestions of a full hub are offered.
  useEffect(() => {
    if (token === null) return;
    let active = true;
    listHubs(token)
      .then((loaded) => {
        if (active) setHubs(loaded);
      })
      .catch(() => {
        // the page still works; ending needs a hub, which the next load may bring
      });
    return () => {
      active = false;
    };
  }, [token]);

  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), CLOCK_TICK_MS);
    return () => clearInterval(timer);
  }, []);

  if (session === null || token === null) {
    return <Navigate to="/login" replace />;
  }

  async function act(booking: DashboardBooking, action: typeof startBooking) {
    if (token === null) return;
    setBusy(booking.id);
    setErrors((previous) => ({ ...previous, [booking.id]: "" }));
    try {
      await action(booking.id, token);
      await reload();
    } catch (failure: unknown) {
      if (failure instanceof ApiError && failure.status === 401) {
        logInAgain();
        return;
      }
      setErrors((previous) => ({ ...previous, [booking.id]: actionError(failure, t) }));
    } finally {
      setBusy(null);
    }
  }

  async function end(booking: DashboardBooking, hubId: string) {
    if (token === null || hubId === "") return;
    setBusy(booking.id);
    setErrors((previous) => ({ ...previous, [booking.id]: "" }));
    setNearby((previous) => ({ ...previous, [booking.id]: [] }));
    try {
      await endRide(booking.id, hubId, token);
      await reload();
    } catch (failure: unknown) {
      if (failure instanceof ApiError && failure.status === 401) {
        logInAgain();
        return;
      }
      setErrors((previous) => ({ ...previous, [booking.id]: endError(failure, t) }));
      setNearby((previous) => ({ ...previous, [booking.id]: nearbyHubsOf(failure) }));
    } finally {
      setBusy(null);
    }
  }

  async function showMore() {
    if (token === null) return;
    setLoadingMore(true);
    try {
      const next = await loadDashboard(token, history.page + 1);
      setHistory((previous) => ({
        items: [...previous.items, ...next.past.items],
        page: next.past.page,
        totalPages: next.past.totalPages,
      }));
    } catch (failure: unknown) {
      if (failure instanceof ApiError && failure.status === 401) {
        logInAgain();
      } else {
        setState("error");
      }
    } finally {
      setLoadingMore(false);
    }
  }

  const empty = ongoing.length === 0 && history.items.length === 0;

  function when(instant: string): string {
    return formatWhen(instant, i18n.language);
  }

  function money(amount: string, booking: DashboardBooking): string {
    return `${amount} ${booking.currency}`;
  }

  function vehicleName(booking: DashboardBooking): string {
    return `${booking.vehicle.code} · ${t(`vehicleType.${booking.vehicle.type}`)}`;
  }

  function nearbyLabel(nearby: NearbyHub): string {
    return t("myRides.endAtNearby", {
      code: nearby.code,
      name: nearby.name,
      free: nearby.freeSlots,
      meters: Math.round(nearby.distanceMeters),
    });
  }

  function errorOf(booking: DashboardBooking) {
    const error = errors[booking.id];
    return (
      error && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )
    );
  }

  function activeCard(booking: DashboardBooking) {
    const elapsed = (booking.elapsedSeconds ?? 0) + Math.floor((now - loadedAt) / 1000);
    const pastPlannedEnd = now > new Date(booking.plannedEnd).getTime();
    const chosenHub = endHub[booking.id] ?? hubs[0]?.id ?? "";
    return (
      <article
        key={booking.id}
        className="booking-card booking-active"
        aria-label={t("myRides.booking", { id: booking.id })}
      >
        <h3 className="vehicle-name">
          <Icon name={booking.vehicle.type === "E_BIKE" ? "bike" : "scooter"} />
          {vehicleName(booking)}
        </h3>
        <dl className="details">
          <Detail term={t("myRides.stateLabel")}>
            <Chip tone={BOOKING_TONES[booking.state]}>{t(`myRides.state.${booking.state}`)}</Chip>
          </Detail>
          <Detail term={t("common.fromHub")}>{hubName(booking.startHub)}</Detail>
          <Detail term={t("myRides.elapsed")} className="elapsed">
            {formatElapsed(elapsed)}
          </Detail>
          <Detail term={t("common.plannedEnd")}>{when(booking.plannedEnd)}</Detail>
          <Detail term={t("common.depositHeld")} className="deposit">
            {money(booking.deposit.amount, booking)}
          </Detail>
        </dl>
        {pastPlannedEnd && <p className="warning">{t("myRides.overtimeMayApply")}</p>}
        {errorOf(booking)}
        <form
          className="form end-form"
          aria-label={t("myRides.endForm")}
          onSubmit={(event) => {
            event.preventDefault();
            void end(booking, chosenHub);
          }}
        >
          <div className="field">
            <label htmlFor={`end-hub-${booking.id}`}>{t("myRides.endAtHub")}</label>
            <select
              id={`end-hub-${booking.id}`}
              value={chosenHub}
              onChange={(e) =>
                setEndHub((previous) => ({ ...previous, [booking.id]: e.target.value }))
              }
            >
              {hubs.map((option) => (
                <option key={option.id} value={option.id}>
                  {hubLabel(option)}
                </option>
              ))}
            </select>
          </div>
          <button
            type="submit"
            className="button"
            disabled={busy === booking.id || hubs.length === 0}
          >
            {t("myRides.endRide")}
          </button>
          {(nearby[booking.id] ?? []).length > 0 && (
            <ul className="choice-list" aria-label={t("myRides.nearbyHubs")}>
              {(nearby[booking.id] ?? []).map((suggestion) => (
                <li key={suggestion.id}>
                  <button
                    type="button"
                    className="button button-secondary"
                    disabled={busy === booking.id}
                    onClick={() => void end(booking, suggestion.id)}
                  >
                    {nearbyLabel(suggestion)}
                  </button>
                </li>
              ))}
            </ul>
          )}
        </form>
      </article>
    );
  }

  function reservedCard(booking: DashboardBooking) {
    return (
      <article
        key={booking.id}
        className="booking-card"
        aria-label={t("myRides.booking", { id: booking.id })}
      >
        <h3 className="vehicle-name">
          <Icon name={booking.vehicle.type === "E_BIKE" ? "bike" : "scooter"} />
          {vehicleName(booking)}
        </h3>
        <dl className="details">
          <Detail term={t("myRides.stateLabel")}>
            <Chip tone={BOOKING_TONES[booking.state]}>{t(`myRides.state.${booking.state}`)}</Chip>
          </Detail>
          <Detail term={t("common.fromHub")}>{hubName(booking.startHub)}</Detail>
          <Detail term={t("myRides.planned")} wide>
            {when(booking.plannedStart)} – {when(booking.plannedEnd)}
          </Detail>
          <Detail term={t("common.depositHeld")} className="deposit">
            {money(booking.deposit.amount, booking)}
          </Detail>
        </dl>
        {booking.startWindowEndsAt !== null && (
          <p>
            {t("myRides.startWindow", {
              start: when(booking.plannedStart),
              end: when(booking.startWindowEndsAt),
            })}
          </p>
        )}
        {errorOf(booking)}
        <div className="home-actions">
          <button
            type="button"
            className="button"
            disabled={!inStartWindow(booking, now) || busy === booking.id}
            onClick={() => void act(booking, startBooking)}
          >
            {t("common.startRide")}
          </button>
          <button
            type="button"
            className="button button-secondary"
            disabled={busy === booking.id}
            onClick={() => void act(booking, cancelBooking)}
          >
            {t("myRides.cancel")}
          </button>
        </div>
      </article>
    );
  }

  /** What happened to the deposit of a booking that is over, as the payments table says. */
  function depositOf(booking: DashboardBooking) {
    const amount = booking.deposit.amount;
    if (booking.deposit.status === "HELD") {
      return <p>{t("myRides.settlementPending", { amount: money(amount, booking) })}</p>;
    }
    if (booking.deposit.status === "RELEASED" && booking.state !== "COMPLETED") {
      return <p>{t("myRides.depositReleased", { amount: money(amount, booking) })}</p>;
    }
    return null;
  }

  function pastCard(booking: DashboardBooking) {
    const ended = booking.state === "COMPLETED";
    const settled = booking.deposit.status !== "HELD";
    return (
      <article
        key={booking.id}
        className="booking-card booking-past"
        aria-label={t("myRides.booking", { id: booking.id })}
      >
        <h3 className="vehicle-name">
          <Icon name={booking.vehicle.type === "E_BIKE" ? "bike" : "scooter"} />
          {vehicleName(booking)}
        </h3>
        <dl className="details">
          <Detail term={t("myRides.stateLabel")}>
            <Chip tone={BOOKING_TONES[booking.state]}>{t(`myRides.state.${booking.state}`)}</Chip>
          </Detail>
          {ended && booking.startedAt !== null && booking.endedAt !== null ? (
            <>
              <Detail term={t("myRides.period")} wide>
                {when(booking.startedAt)} – {when(booking.endedAt)}
              </Detail>
              <Detail term={t("myRides.hubs")}>
                {booking.startHub.code} → {booking.endHub?.code}
              </Detail>
            </>
          ) : (
            <>
              <Detail term={t("myRides.planned")} wide>
                {when(booking.plannedStart)} – {when(booking.plannedEnd)}
              </Detail>
              <Detail term={t("myRides.hub")}>{hubName(booking.startHub)}</Detail>
            </>
          )}
          <Detail term={t("myRides.deposit")} className="deposit">
            {money(booking.deposit.amount, booking)}
          </Detail>
          {ended && (
            <>
              <Detail term={t("myRides.late")} className="late">
                {t("myRides.lateMinutes", { count: booking.lateMinutes ?? 0 })}
              </Detail>
              <Detail term={t("myRides.overtime")} className="overtime">
                {money(booking.overtimeCharge ?? "0.00", booking)}
              </Detail>
            </>
          )}
          {ended && settled && (
            <>
              <Detail term={t("myRides.taken")} className="captured">
                {money(booking.deposit.captured, booking)}
              </Detail>
              <Detail term={t("myRides.givenBack")} className="released">
                {money(booking.deposit.released, booking)}
              </Detail>
            </>
          )}
          {settled && (
            <>
              <Detail term={t("myRides.total")} className="total">
                {money(booking.total, booking)}
              </Detail>
            </>
          )}
        </dl>
        {booking.cancelReason !== null && (
          <p>{t(`myRides.cancelReason.${booking.cancelReason}`)}</p>
        )}
        {booking.state === "EXPIRED" && <p>{t("myRides.notStartedInTime")}</p>}
        {depositOf(booking)}
      </article>
    );
  }

  return (
    <Page
      title={t("common.myRides")}
      action={
        <Link className="button" to="/vehicles/search">
          {t("common.findVehicle")}
        </Link>
      }
    >
      {state === "loading" && <p className="loading">{t("myRides.loading")}</p>}
      {state === "error" && (
        <p role="alert" className="form-error">
          {t("common.genericError")}
        </p>
      )}
      {state === "ready" && empty && <p className="empty">{t("myRides.noRides")}</p>}

      {state === "ready" && !empty && (
        <>
          <section aria-labelledby="now-heading">
            <h2 id="now-heading">{t("myRides.now")}</h2>
            {ongoing.length === 0 && <p className="muted">{t("myRides.nothingNow")}</p>}
            {ongoing.map((booking) =>
              booking.state === "ACTIVE" ? activeCard(booking) : reservedCard(booking),
            )}
          </section>

          <section aria-labelledby="history-heading">
            <h2 id="history-heading">{t("myRides.history")}</h2>
            {history.items.length === 0 && <p className="muted">{t("myRides.noPast")}</p>}
            {history.items.map(pastCard)}
            {history.page + 1 < history.totalPages && (
              <button
                type="button"
                className="button button-secondary"
                disabled={loadingMore}
                onClick={() => void showMore()}
              >
                {t("myRides.showMore")}
              </button>
            )}
          </section>
        </>
      )}
    </Page>
  );
}
