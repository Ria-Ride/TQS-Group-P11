import { useCallback, useEffect, useState } from "react";
import { Link, Navigate, useNavigate } from "react-router";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { listHubs, type Hub } from "../api/fleet";
import {
  changeServiceLevel,
  getBusinessKpis,
  getTechnicalKpis,
  type BusinessKpis,
  type KpiQuery,
  type Metric,
  type TechnicalKpis,
} from "../api/kpis";
import { clearSession, loadSession } from "../auth/session";
import { Logo } from "../components/Logo";
import { TableScroll } from "../components/TableScroll";
import { GENERIC_ERROR } from "./messages";

type PageState = "loading" | "forbidden" | "ready" | "error";

const NO_ACCESS = "You do not have access to this page.";
const KPI_ROLES = ["CLIENT_MANAGER", "ADMIN"];
const NO_DATA = "No data";

/** The first message the server gave about the fields, or null if it gave none. */
function firstFieldError(failure: unknown): string | null {
  if (failure instanceof ApiError && failure.status === 400) {
    return Object.values(failure.fieldErrors)[0] ?? null;
  }
  return null;
}

function percent(value: number | null): string {
  return value === null ? NO_DATA : `${value.toFixed(1)} %`;
}

/**
 * US15: the client manager follows the service without operator reports: availability and
 * utilization per hub with the hubs below the SLA marked (BR22), uses per day, the average time to
 * repair, and the technical metrics against the SLOs. The availability target can be changed here.
 * Days are UTC days, as the backend counts them; the start of the measuring is shown in the
 * viewer's time zone. Hiding the page from other roles is only for the user; the API refuses them
 * (BR23).
 */
export function KpiPage() {
  const navigate = useNavigate();
  const [session] = useState(loadSession);
  const [state, setState] = useState<PageState>("loading");
  const [hubs, setHubs] = useState<Hub[]>([]);
  const [business, setBusiness] = useState<BusinessKpis | null>(null);
  const [technical, setTechnical] = useState<TechnicalKpis | null>(null);
  const [query, setQuery] = useState<KpiQuery>({});
  const [periodError, setPeriodError] = useState<string | null>(null);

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
    let active = true; // ignore a late answer if the page was left meanwhile
    async function load(token: string, userId: string) {
      try {
        const profile = await getProfile(userId, token);
        if (!active) return;
        if (!KPI_ROLES.includes(profile.role)) {
          setState("forbidden");
          return;
        }
        const [hubList, kpis, metrics] = await Promise.all([
          listHubs(token),
          getBusinessKpis({}, token),
          getTechnicalKpis(token),
        ]);
        if (!active) return;
        setHubs(hubList);
        setBusiness(kpis);
        setTechnical(metrics);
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

  const reload = useCallback(
    async (next: KpiQuery) => {
      if (session === null) return;
      setPeriodError(null);
      try {
        setBusiness(await getBusinessKpis(next, session.accessToken));
      } catch (failure: unknown) {
        const message = firstFieldError(failure);
        if (message !== null) {
          setPeriodError(message);
        } else {
          handleFailure(failure);
        }
      }
    },
    [session, handleFailure],
  );

  if (session === null) {
    return <Navigate to="/login" replace />;
  }

  return (
    <main className="page">
      <Logo />
      <section className="card card-wide" aria-live="polite">
        <h1>Service KPIs</h1>
        {state === "loading" && <p>Loading the KPIs…</p>}
        {state === "forbidden" && (
          <p role="alert" className="form-error">
            {NO_ACCESS}
          </p>
        )}
        {state === "error" && (
          <p role="alert" className="form-error">
            {GENERIC_ERROR}
          </p>
        )}
        {state === "ready" && business !== null && technical !== null && (
          <>
            <PeriodForm
              hubs={hubs}
              error={periodError}
              onShow={(next) => {
                setQuery(next);
                void reload(next);
              }}
            />
            <BusinessSection kpis={business} />
            <ServiceLevelForm
              current={business.availabilityTarget}
              token={session.accessToken}
              onSaved={() => void reload(query)}
            />
            <TechnicalSection kpis={technical} />
          </>
        )}
        <p className="switch">
          <Link to="/">Back to home</Link>
        </p>
      </section>
    </main>
  );
}

function PeriodForm({
  hubs,
  error,
  onShow,
}: {
  hubs: Hub[];
  error: string | null;
  onShow: (query: KpiQuery) => void;
}) {
  const [from, setFrom] = useState("");
  const [to, setTo] = useState("");
  const [hubId, setHubId] = useState("");

  return (
    <form
      className="form"
      aria-label="Period"
      onSubmit={(event) => {
        event.preventDefault();
        onShow({
          from: from || undefined,
          to: to || undefined,
          hubId: hubId || undefined,
        });
      }}
    >
      <p className="muted">Days are UTC days. Leave both dates empty for the last 7 days.</p>
      <label>
        From
        <input type="date" value={from} onChange={(event) => setFrom(event.target.value)} />
      </label>
      <label>
        To
        <input type="date" value={to} onChange={(event) => setTo(event.target.value)} />
      </label>
      <label>
        Hub
        <select value={hubId} onChange={(event) => setHubId(event.target.value)}>
          <option value="">All hubs</option>
          {hubs.map((hub) => (
            <option key={hub.id} value={hub.id}>
              {hub.code} – {hub.name}
            </option>
          ))}
        </select>
      </label>
      {error !== null && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
      <button type="submit">Show</button>
    </form>
  );
}

/** BR22: below the SLA is written out, so it does not rely on colour alone. */
function BusinessSection({ kpis }: { kpis: BusinessKpis }) {
  return (
    <>
      <h2>
        {kpis.from} to {kpis.to}
      </h2>
      <p>
        Availability target: {kpis.availabilityTarget.toFixed(1)} %. Whole fleet: availability{" "}
        {percent(kpis.fleet.availability)}, utilization {percent(kpis.fleet.utilization)}.
      </p>

      <h2 id="kpi-hubs-title">Hubs</h2>
      <TableScroll label="Hubs">
        <table className="fleet-table" aria-labelledby="kpi-hubs-title">
          <thead>
            <tr>
              <th scope="col">Code</th>
              <th scope="col">Name</th>
              <th scope="col">Availability</th>
              <th scope="col">Utilization</th>
              <th scope="col">SLA</th>
            </tr>
          </thead>
          <tbody>
            {kpis.hubs.map((hub) => (
              <tr key={hub.hubId} className={hub.belowSla ? "late" : undefined}>
                <td>{hub.code}</td>
                <td>{hub.name}</td>
                <td>{percent(hub.availability)}</td>
                <td>{percent(hub.utilization)}</td>
                <td>{hub.belowSla ? "Below the SLA" : "Compliant"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </TableScroll>

      <h2 id="kpi-uses-title">Uses per day</h2>
      <TableScroll label="Uses per day">
        <table className="fleet-table" aria-labelledby="kpi-uses-title">
          <thead>
            <tr>
              <th scope="col">Day</th>
              <th scope="col">Uses</th>
            </tr>
          </thead>
          <tbody>
            {kpis.usesPerDay.map((day) => (
              <tr key={day.day}>
                <td>{day.day}</td>
                <td>{day.uses}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </TableScroll>
      <p>
        Average time to repair:{" "}
        {kpis.averageTimeToRepairHours === null
          ? "no ticket closed in the period"
          : `${kpis.averageTimeToRepairHours.toFixed(1)} hours`}
      </p>
    </>
  );
}

function ServiceLevelForm({
  current,
  token,
  onSaved,
}: {
  current: number;
  token: string;
  onSaved: () => void;
}) {
  const [target, setTarget] = useState(current.toFixed(1));
  const [error, setError] = useState<string | null>(null);

  async function submit() {
    setError(null);
    try {
      await changeServiceLevel(target, token);
      onSaved();
    } catch (failure: unknown) {
      setError(firstFieldError(failure) ?? GENERIC_ERROR);
    }
  }

  return (
    <form
      className="form"
      aria-label="Service level"
      onSubmit={(event) => {
        event.preventDefault();
        void submit();
      }}
    >
      <label>
        New availability target (%)
        <input
          inputMode="decimal"
          value={target}
          onChange={(event) => setTarget(event.target.value)}
        />
      </label>
      {error !== null && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
      <button type="submit">Save target</button>
    </form>
  );
}

function metricText(value: number | null, unit: string): string {
  return value === null ? NO_DATA : `${value} ${unit}`;
}

function metRow(name: string, metric: Metric) {
  const status = metric.met === null ? NO_DATA : metric.met ? "Met" : "Not met";
  return (
    <tr key={name} className={metric.met === false ? "late" : undefined}>
      <td>{name}</td>
      <td>{metricText(metric.value, metric.unit)}</td>
      <td>{metricText(metric.slo, metric.unit)}</td>
      <td>{status}</td>
    </tr>
  );
}

function TechnicalSection({ kpis }: { kpis: TechnicalKpis }) {
  return (
    <>
      <h2 id="kpi-technical-title">Technical metrics</h2>
      <p className="muted">
        Measured since <time dateTime={kpis.since}>{new Date(kpis.since).toLocaleString()}</time>.
        Latency and lag are over the last minutes; the error rate is since then.
      </p>
      <TableScroll label="Technical metrics">
        <table className="fleet-table" aria-labelledby="kpi-technical-title">
          <thead>
            <tr>
              <th scope="col">Metric</th>
              <th scope="col">Value</th>
              <th scope="col">SLO (at most)</th>
              <th scope="col">Status</th>
            </tr>
          </thead>
          <tbody>
            {metRow("API latency (p95)", kpis.apiLatencyP95)}
            {metRow("Error rate (5xx)", kpis.errorRate)}
            {metRow("Telemetry lag (p95)", kpis.telemetryLag)}
          </tbody>
        </table>
      </TableScroll>
    </>
  );
}
