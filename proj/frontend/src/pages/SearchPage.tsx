import { useCallback, useEffect, useState } from "react";
import type { TFunction } from "i18next";
import { Trans, useTranslation } from "react-i18next";
import { Link, Navigate, useNavigate, useSearchParams } from "react-router";
import { bookForLater, listVehicleTypes, startRide, type Booking } from "../api/bookings";
import { ApiError } from "../api/client";
import {
  listHubs,
  searchHubVehicles,
  type Hub,
  type HubVehicle,
  type VehicleType,
} from "../api/fleet";
import { getRules } from "../api/backoffice";
import { listPasses, type Pass } from "../api/passes";
import { clearSession, loadSession } from "../auth/session";
import { Bar } from "../components/Bar";
import { Chip } from "../components/Chip";
import { Detail } from "../components/Detail";
import { HubMap } from "../components/HubMap";
import { Icon } from "../components/Icon";
import { Page } from "../components/Page";
import { TableScroll } from "../components/TableScroll";
import { formatWhen } from "../i18n/format";
import { hubLabel, VEHICLE_TYPES } from "./fleetLabels";
import { TEST_CARDS } from "./testCards";

type PageState = "loading" | "ready" | "error";

/**
 * The lengths of ride a tourist can search for and plan. Only those up to the longest booking of
 * the rules of use are offered (BR5); while the rules are unknown, all are, and the server stays
 * the authority: a ride it refuses is explained to the tourist.
 */
const RIDE_LENGTHS = [30, 60, 120, 180, 240, 480] as const;
type RideLength = (typeof RIDE_LENGTHS)[number];
const DEFAULT_START_MINUTES: RideLength = 60;

/** The ride lengths allowed by the longest booking, or all of them when it is unknown. */
function lengthsUpTo(maxBookingMinutes: number | null): RideLength[] {
  return RIDE_LENGTHS.filter((option) => maxBookingMinutes === null || option <= maxBookingMinutes);
}

/** Above this, no battery can do the ride (the API does not cap the percentage at 100). */
const FULL_BATTERY = 100;

/** What a tourist reads next to a vehicle that cannot be booked (BR1, BR2). */
function unbookableText(vehicle: HubVehicle, t: TFunction): string {
  switch (vehicle.unbookableReason) {
    case "NOT_AVAILABLE":
      return t("search.unbookable.notAvailable", { state: t(`vehicleState.${vehicle.state}`) });
    case "NO_BATTERY_READING":
      return t("search.unbookable.noReading");
    case "LOW_BATTERY":
      return t("search.unbookable.lowBattery", { percent: vehicle.requiredBatteryPercent });
    case "INSUFFICIENT_FOR_DURATION":
      return vehicle.requiredBatteryPercent > FULL_BATTERY
        ? t("search.unbookable.tooLong")
        : t("search.unbookable.notEnough", { percent: vehicle.requiredBatteryPercent });
    case null:
      return t("search.unbookable.bookable");
  }
}

/** A Date as a datetime-local value ("YYYY-MM-DDTHH:mm") in the browser's zone. */
function toLocalInput(at: Date): string {
  const pad = (n: number) => String(n).padStart(2, "0");
  return (
    `${at.getFullYear()}-${pad(at.getMonth() + 1)}-${pad(at.getDate())}` +
    `T${pad(at.getHours())}:${pad(at.getMinutes())}`
  );
}

/**
 * The latest start that lets a ride of this length end inside one of the passes, or null when no
 * pass covers a ride after now. The API stays the authority on the rules.
 */
function latestStart(passes: Pass[], rideMinutes: number, now: number): Date | null {
  if (passes.length === 0) return null;
  const lastEnd = Math.max(...passes.map((pass) => new Date(pass.validTo).getTime()));
  const latest = lastEnd - rideMinutes * 60_000;
  return latest > now ? new Date(latest) : null;
}

/** A refused start: what to tell the tourist, and what the page offers next. */
interface StartError {
  message: string;
  /** No valid pass for this vehicle: offer to buy one. */
  buyPass: boolean;
  /** The vehicle may have just been taken: search the hub again. */
  searchAgain: boolean;
}

function startError(failure: unknown, later: boolean, t: TFunction): StartError {
  const refusal = (message: string, buyPass = false, searchAgain = false): StartError => ({
    message,
    buyPass,
    searchAgain,
  });
  if (!(failure instanceof ApiError)) {
    return refusal(t("common.genericError"));
  }
  const fields = failure.fieldErrors;
  if (failure.status === 402) return refusal(t("search.refusal.depositDeclined"));
  if (failure.status === 504) return refusal(t("search.refusal.depositTimeout"));
  if ("vehicleId" in fields) return refusal(t("search.refusal.vehicleTaken"), false, true);
  if ("pass" in fields) return refusal(t("search.refusal.needPass"), true);
  if ("booking" in fields) {
    return refusal(t(later ? "search.refusal.laterOverlap" : "search.refusal.rideInProgress"));
  }
  if ("plannedStart" in fields) return refusal(t("search.refusal.startInFuture"));
  if ("plannedEnd" in fields) return refusal(t("search.refusal.tooLong"));
  return refusal(t("common.genericError"));
}

/**
 * The ride length picked in the search, if the start offers it; otherwise one hour, or the shortest
 * length offered when one hour is above the longest booking.
 */
function startLengthFor(minutes: number | null, offered: RideLength[]): number {
  const picked = offered.find((option) => option === minutes);
  if (picked !== undefined) return picked;
  return offered.includes(DEFAULT_START_MINUTES)
    ? DEFAULT_START_MINUTES
    : (offered[0] ?? DEFAULT_START_MINUTES);
}

/** A started ride and the code of its vehicle, to show it to the tourist. */
interface StartedRide {
  booking: Booking;
  vehicleCode: string;
}

function rowClass(vehicle: HubVehicle, selected: boolean): string | undefined {
  if (selected) return "selected";
  return vehicle.bookable ? undefined : "unbookable";
}

/** Brings the start of a ride into view when it opens: on a phone it is below the vehicles. */
function showStart(section: HTMLElement | null) {
  section?.scrollIntoView?.({ block: "nearest" });
}

/**
 * US02: a tourist picks a hub, optionally a vehicle type and the length of the ride, and sees the
 * vehicles of the hub with their battery. A vehicle that cannot be booked (BR1, BR2) is listed with
 * the reason and cannot be selected. Which vehicles can be booked is decided by the API, not here.
 *
 * US04: selecting a bookable vehicle opens the start of a ride: its duration, the deposit of the
 * vehicle's type (shown before confirming, BR11) and a test card of the simulated gateway. The
 * rules are checked by the API; a refusal is explained in words for tourists.
 *
 * US05: the tourist can instead book the vehicle for later, picking the start; the picker is
 * bounded by the end of the tourist's passes (BR4). The vehicle is then Reserved until it is
 * started from My rides in its window (BR7), cancelled, or expires.
 */
export function SearchPage() {
  const { t, i18n } = useTranslation();
  const navigate = useNavigate();
  const [session] = useState(loadSession);
  const [state, setState] = useState<PageState>("loading");
  const [hubs, setHubs] = useState<Hub[]>([]);
  const [hubId, setHubId] = useState("");
  const [type, setType] = useState<VehicleType | null>(null);
  const [minutes, setMinutes] = useState<number | null>(null);
  const [vehicles, setVehicles] = useState<HubVehicle[]>([]);
  const [selected, setSelected] = useState<string | null>(null);
  const [searchRound, setSearchRound] = useState(0);

  const [deposits, setDeposits] = useState<Partial<Record<VehicleType, string>> | null>(null);
  const [depositsFailed, setDepositsFailed] = useState(false);
  const [maxBookingMinutes, setMaxBookingMinutes] = useState<number | null>(null);
  const [rideMinutes, setRideMinutes] = useState<number>(DEFAULT_START_MINUTES);
  const [card, setCard] = useState<string>(TEST_CARDS[0]);
  const [busy, setBusy] = useState(false);
  const [refusal, setRefusal] = useState<StartError | null>(null);
  const [ride, setRide] = useState<StartedRide | null>(null);
  // US05: start now (US04) or book for a later period.
  const [later, setLater] = useState(false);
  const [startAt, setStartAt] = useState("");
  const [passes, setPasses] = useState<Pass[] | null>(null);

  // The home page links to one hub.
  const [searchParams] = useSearchParams();
  const [askedHub] = useState(() => searchParams.get("hub"));

  const token = session?.accessToken ?? null;

  const logInAgain = useCallback(() => {
    clearSession(); // expired, invalid or deactivated
    navigate("/login", { replace: true });
  }, [navigate]);

  const handleFailure = useCallback(
    (failure: unknown) => {
      if (failure instanceof ApiError && failure.status === 401) {
        logInAgain();
      } else {
        setState("error");
      }
    },
    [logInAgain],
  );

  // The hubs to choose from.
  useEffect(() => {
    if (token === null) return;
    let active = true;
    listHubs(token)
      .then((loaded) => {
        if (!active) return;
        setHubs(loaded);
        setHubId((loaded.find((hub) => hub.id === askedHub) ?? loaded[0])?.id ?? "");
        setState(loaded.length === 0 ? "ready" : "loading");
      })
      .catch((failure: unknown) => {
        if (active) handleFailure(failure);
      });
    return () => {
      active = false;
    };
  }, [token, handleFailure, askedHub]);

  // The deposit of each vehicle type, to show it before a ride is started (BR11). Without it the
  // search still works, but no ride can be started.
  useEffect(() => {
    if (token === null) return;
    let active = true;
    listVehicleTypes(token)
      .then((types) => {
        if (!active) return;
        const byType: Partial<Record<VehicleType, string>> = {};
        for (const vehicleType of types) {
          byType[vehicleType.type] = `${vehicleType.depositAmount} ${vehicleType.currency}`;
        }
        setDeposits(byType);
      })
      .catch((failure: unknown) => {
        if (!active) return;
        if (failure instanceof ApiError && failure.status === 401) {
          logInAgain();
        } else {
          setDepositsFailed(true);
        }
      });
    return () => {
      active = false;
    };
  }, [token, logInAgain]);

  // The longest booking of the rules of use (BR5), to offer no ride length above it. Without it
  // every length is offered and the server refuses one that is too long.
  useEffect(() => {
    if (token === null) return;
    let active = true;
    getRules(token)
      .then((rules) => {
        if (active) setMaxBookingMinutes(rules.maxBookingMinutes);
      })
      .catch((failure: unknown) => {
        if (active && failure instanceof ApiError && failure.status === 401) logInAgain();
      });
    return () => {
      active = false;
    };
  }, [token, logInAgain]);

  // The vehicles of the chosen hub, again whenever a choice changes or a start asks for a fresh
  // search. A late answer to an older choice is ignored, so the list always matches the page.
  useEffect(() => {
    if (token === null || hubId === "") return;
    let active = true;
    setSelected(null);
    searchHubVehicles(hubId, { type, minutes }, token)
      .then((found) => {
        if (!active) return;
        setVehicles(found);
        setState("ready");
      })
      .catch((failure: unknown) => {
        if (active) handleFailure(failure);
      });
    return () => {
      active = false;
    };
  }, [token, hubId, type, minutes, searchRound, handleFailure]);

  if (session === null) {
    return <Navigate to="/login" replace />;
  }

  const nothingToBook = state === "ready" && !vehicles.some((vehicle) => vehicle.bookable);
  const chosen = vehicles.find((vehicle) => vehicle.id === selected);
  const deposit = chosen === undefined ? undefined : deposits?.[chosen.type];
  const rideLengths = lengthsUpTo(maxBookingMinutes);

  function choose(vehicleId: string) {
    setSelected(vehicleId);
    setRideMinutes(startLengthFor(minutes, rideLengths));
    setRefusal(null);
  }

  /** US05: the passes bound a ride for later; read once, when the tourist first asks for one. */
  function chooseLater() {
    setLater(true);
    if (token === null || passes !== null) return;
    listPasses(token)
      .then(setPasses)
      .catch((failure: unknown) => {
        if (failure instanceof ApiError && failure.status === 401) {
          logInAgain();
        } else {
          setPasses([]);
        }
      });
  }

  const latest = passes === null ? null : latestStart(passes, rideMinutes, Date.now());
  const noPassForLater = later && passes !== null && latest === null;

  async function start() {
    if (token === null || chosen === undefined) return;
    setBusy(true);
    setRefusal(null);
    const startsAt = later ? new Date(startAt).getTime() : Date.now();
    const plannedEnd = new Date(startsAt + rideMinutes * 60_000).toISOString();
    try {
      const booking = later
        ? await bookForLater(
            {
              vehicleId: chosen.id,
              plannedStart: new Date(startsAt).toISOString(),
              plannedEnd,
              paymentToken: card,
            },
            token,
          )
        : await startRide({ vehicleId: chosen.id, plannedEnd, paymentToken: card }, token);
      setRide({ booking, vehicleCode: chosen.code });
      // The vehicle is InUse or Reserved now, so the list on the page is out of date (BR2).
      setSearchRound((round) => round + 1);
    } catch (failure: unknown) {
      if (failure instanceof ApiError && failure.status === 401) {
        logInAgain();
        return;
      }
      const refused = startError(failure, later, t);
      setRefusal(refused);
      if (refused.searchAgain) {
        setSearchRound((round) => round + 1);
      }
    } finally {
      setBusy(false);
    }
  }

  const startHub =
    ride === null ? undefined : hubs.find((hub) => hub.id === ride.booking.startHubId);

  return (
    <Page title={t("common.findVehicle")}>
      {state === "error" && (
        <p role="alert" className="form-error">
          {t("common.genericError")}
        </p>
      )}

      {state === "ready" && hubs.length === 0 && <p className="empty">{t("search.noHubs")}</p>}

      {state === "loading" && hubs.length === 0 && <p className="loading">{t("search.loading")}</p>}

      {hubs.length > 0 && (
        <div className="search-layout">
          <form
            className="panel search-filters"
            aria-label={t("search.filters")}
            onSubmit={(e) => e.preventDefault()}
          >
            <div className="field">
              <label htmlFor="search-hub">{t("search.hub")}</label>
              <select id="search-hub" value={hubId} onChange={(e) => setHubId(e.target.value)}>
                {hubs.map((hub) => (
                  <option key={hub.id} value={hub.id}>
                    {hubLabel(hub)}
                  </option>
                ))}
              </select>
            </div>
            <div className="field">
              <label htmlFor="search-type">{t("search.vehicleType")}</label>
              <select
                id="search-type"
                value={type ?? ""}
                onChange={(e) =>
                  setType(e.target.value === "" ? null : (e.target.value as VehicleType))
                }
              >
                <option value="">{t("search.allTypes")}</option>
                {VEHICLE_TYPES.map((option) => (
                  <option key={option} value={option}>
                    {t(`vehicleType.${option}`)}
                  </option>
                ))}
              </select>
            </div>
            <div className="field">
              <label htmlFor="search-ride">{t("search.rideLength")}</label>
              <select
                id="search-ride"
                value={minutes === null ? "" : String(minutes)}
                onChange={(e) => setMinutes(e.target.value === "" ? null : Number(e.target.value))}
              >
                <option value="">{t("search.notSure")}</option>
                {rideLengths.map((option) => (
                  <option key={option} value={option}>
                    {t(`search.upTo.m${option}`)}
                  </option>
                ))}
              </select>
            </div>
          </form>

          {hubs.length > 1 && (
            <div className="search-map">
              <HubMap hubs={hubs} selectedId={hubId} onSelect={setHubId} />
            </div>
          )}

          <div className="stack">
            {state === "loading" && <p className="loading">{t("search.loading")}</p>}

            {nothingToBook && (
              <p className="empty" aria-live="polite">
                {t("search.nothingToBook")}
              </p>
            )}

            {state === "ready" && vehicles.length > 0 && (
              <div className="panel panel-table">
                <TableScroll label={t("search.table")}>
                  <table
                    className="fleet-table vehicle-list stack-on-phone"
                    aria-label={t("search.table")}
                  >
                    <thead>
                      <tr>
                        <th scope="col">{t("common.vehicle")}</th>
                        <th scope="col">{t("search.type")}</th>
                        <th scope="col">{t("search.battery")}</th>
                        <th scope="col">{t("search.status")}</th>
                        <th scope="col">
                          <span className="visually-hidden">{t("search.choose")}</span>
                        </th>
                      </tr>
                    </thead>
                    <tbody>
                      {vehicles.map((vehicle) => (
                        <tr key={vehicle.id} className={rowClass(vehicle, vehicle.id === selected)}>
                          <th scope="row">
                            <span className="vehicle-name">
                              <Icon name={vehicle.type === "E_BIKE" ? "bike" : "scooter"} />
                              {vehicle.code}
                            </span>
                          </th>
                          <td data-label={t("search.type")}>{t(`vehicleType.${vehicle.type}`)}</td>
                          <td data-label={t("search.battery")}>
                            {vehicle.batteryPercent === null
                              ? t("search.batteryUnknown")
                              : `${vehicle.batteryPercent}%`}
                            {vehicle.batteryPercent !== null && (
                              <Bar
                                value={vehicle.batteryPercent}
                                max={100}
                                tone={
                                  vehicle.batteryPercent < vehicle.requiredBatteryPercent
                                    ? "warn"
                                    : "plain"
                                }
                              />
                            )}
                          </td>
                          <td data-label={t("search.status")}>
                            <Chip tone={vehicle.bookable ? "good" : "idle"}>
                              {unbookableText(vehicle, t)}
                            </Chip>
                          </td>
                          <td>
                            <button
                              type="button"
                              className="button button-select"
                              disabled={!vehicle.bookable}
                              aria-pressed={selected === vehicle.id}
                              onClick={() => choose(vehicle.id)}
                            >
                              {selected === vehicle.id ? t("search.selected") : t("search.select")}
                            </button>
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </TableScroll>
              </div>
            )}

            {refusal !== null && (
              <div role="alert" className="form-error">
                <p>{refusal.message}</p>
                {refusal.buyPass && (
                  <Link className="button button-small" to="/passes/buy">
                    {t("common.buyPass")}
                  </Link>
                )}
              </div>
            )}

            {ride !== null && ride.booking.state === "RESERVED" && (
              <section
                className="panel confirmation"
                aria-labelledby="ride-title"
                aria-live="polite"
              >
                <h2 id="ride-title">{t("search.reserved.title")}</h2>
                <dl className="details">
                  <Detail term={t("common.vehicle")}>{ride.vehicleCode}</Detail>
                  <Detail term={t("search.reserved.atHub")}>
                    {startHub === undefined ? ride.booking.startHubId : hubLabel(startHub)}
                  </Detail>
                  <Detail term={t("search.reserved.startBetween")}>
                    {ride.booking.startWindowEndsAt === null
                      ? formatWhen(ride.booking.plannedStart, i18n.language)
                      : t("search.reserved.window", {
                          start: formatWhen(ride.booking.plannedStart, i18n.language),
                          end: formatWhen(ride.booking.startWindowEndsAt, i18n.language),
                        })}
                  </Detail>
                  <Detail term={t("common.plannedEnd")}>
                    {formatWhen(ride.booking.plannedEnd, i18n.language)}
                  </Detail>
                  <Detail
                    term={t("common.depositHeld")}
                  >{`${ride.booking.deposit} ${ride.booking.currency}`}</Detail>
                </dl>
                <p>
                  <Trans
                    i18nKey="search.reserved.hint"
                    components={{ a: <Link to="/bookings" /> }}
                  />
                </p>
              </section>
            )}

            {ride !== null && ride.booking.state !== "RESERVED" && (
              <section
                className="panel confirmation"
                aria-labelledby="ride-title"
                aria-live="polite"
              >
                <h2 id="ride-title">{t("search.started.title")}</h2>
                <dl className="details">
                  <Detail term={t("common.vehicle")}>{ride.vehicleCode}</Detail>
                  <Detail term={t("common.fromHub")}>
                    {startHub === undefined ? ride.booking.startHubId : hubLabel(startHub)}
                  </Detail>
                  <Detail term={t("common.plannedEnd")}>
                    {formatWhen(ride.booking.plannedEnd, i18n.language)}
                  </Detail>
                  <Detail
                    term={t("common.depositHeld")}
                  >{`${ride.booking.deposit} ${ride.booking.currency}`}</Detail>
                </dl>
                <p>{t("search.started.unlocking")}</p>
                <p>
                  <Trans
                    i18nKey="search.started.hint"
                    components={{ a: <Link to="/bookings" /> }}
                  />
                </p>
              </section>
            )}

            {ride === null && chosen !== undefined && (
              <section className="panel" aria-labelledby="start-title" ref={showStart}>
                <h2 id="start-title">{t("search.start.title")}</h2>
                <p className="muted" aria-live="polite">
                  {t("search.start.selected", { code: chosen.code })}
                </p>
                <form
                  className="form start-form"
                  aria-label={t("search.start.title")}
                  onSubmit={(event) => {
                    event.preventDefault();
                    void start();
                  }}
                >
                  <div className="field">
                    <span id="start-when-label" className="field-label">
                      {t("search.start.when")}
                    </span>
                    <div
                      role="radiogroup"
                      aria-labelledby="start-when-label"
                      className="choice-list choice-row"
                    >
                      <label className="choice">
                        <input
                          type="radio"
                          name="start-when"
                          checked={!later}
                          onChange={() => setLater(false)}
                        />
                        <span>{t("search.start.now")}</span>
                      </label>
                      <label className="choice">
                        <input
                          type="radio"
                          name="start-when"
                          checked={later}
                          onChange={chooseLater}
                        />
                        <span>{t("search.start.later")}</span>
                      </label>
                    </div>
                  </div>

                  {later && (
                    <div className="field">
                      <label htmlFor="start-at">{t("search.start.startAt")}</label>
                      <input
                        id="start-at"
                        type="datetime-local"
                        value={startAt}
                        min={toLocalInput(new Date(Date.now() + 60_000))}
                        max={latest === null ? undefined : toLocalInput(latest)}
                        onChange={(e) => setStartAt(e.target.value)}
                      />
                      {noPassForLater && (
                        <p className="muted">
                          {t("search.refusal.noPassForLater")}{" "}
                          <Link to="/passes/buy">{t("common.buyPass")}</Link>
                        </p>
                      )}
                    </div>
                  )}

                  <div className="field">
                    <label htmlFor="start-duration">{t("search.start.duration")}</label>
                    <select
                      id="start-duration"
                      value={String(rideMinutes)}
                      onChange={(e) => setRideMinutes(Number(e.target.value))}
                    >
                      {rideLengths.map((option) => (
                        <option key={option} value={option}>
                          {t(`search.start.length.m${option}`)}
                        </option>
                      ))}
                    </select>
                  </div>

                  {deposit !== undefined && (
                    <p className="note">{t("search.start.deposit", { deposit })}</p>
                  )}
                  {deposit === undefined && depositsFailed && (
                    <p className="muted">{t("search.depositsUnknown")}</p>
                  )}

                  <div className="field">
                    <span id="start-card-label" className="field-label">
                      {t("common.testCard")}
                    </span>
                    <p className="muted">{t("search.start.simulated")}</p>
                    <div
                      role="radiogroup"
                      aria-labelledby="start-card-label"
                      className="choice-list"
                    >
                      {TEST_CARDS.map((option) => (
                        <label key={option} className="choice">
                          <input
                            type="radio"
                            name="start-card"
                            value={option}
                            checked={option === card}
                            onChange={() => setCard(option)}
                          />
                          <span>{t(`testCards.${option}`)}</span>
                        </label>
                      ))}
                    </div>
                  </div>

                  <button
                    type="submit"
                    className="button"
                    disabled={
                      busy || deposit === undefined || (later && (startAt === "" || noPassForLater))
                    }
                  >
                    {later ? t("search.start.bookForLater") : t("common.startRide")}
                  </button>
                </form>
              </section>
            )}
          </div>
        </div>
      )}
    </Page>
  );
}
