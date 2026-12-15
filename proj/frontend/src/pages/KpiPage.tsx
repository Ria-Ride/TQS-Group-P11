import { useCallback, useEffect, useState } from "react";
import { Navigate, useNavigate } from "react-router";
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
import { Bar } from "../components/Bar";
import { Chip, type Tone } from "../components/Chip";
import { Page, PageStatus } from "../components/Page";
import { TableScroll } from "../components/TableScroll";
import { TextField } from "../components/TextField";
import { GENERIC_ERROR } from "./messages";

type PageState = "loading" | "forbidden" | "ready" | "error";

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
    <Page title="Service KPIs" live>
      <PageStatus state={state} loading="Loading the KPIs…" />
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
          <div className="with-form">
            <TechnicalSection kpis={technical} />
            <ServiceLevelForm
              current={business.availabilityTarget}
              token={session.accessToken}
              onSaved={() => void reload(query)}
            />
          </div>
        </>
      )}
    </Page>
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
      className="panel filters"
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
      <TextField id="kpi-from" label="From" type="date" value={from} onChange={setFrom} />
      <TextField id="kpi-to" label="To" type="date" value={to} onChange={setTo} />
      <div className="field">
        <label htmlFor="kpi-hub">Hub</label>
        <select id="kpi-hub" value={hubId} onChange={(event) => setHubId(event.target.value)}>
          <option value="">All hubs</option>
          {hubs.map((hub) => (
            <option key={hub.id} value={hub.id}>
              {hub.code} – {hub.name}
            </option>
          ))}
        </select>
      </div>
      <button type="submit" className="button">
        Show
      </button>
      {error !== null && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
    </form>
  );
}

/** BR22: below the SLA is written out, so it does not rely on colour alone. */
function BusinessSection({ kpis }: { kpis: BusinessKpis }) {
  const uses = kpis.usesPerDay.reduce((sum, day) => sum + day.uses, 0);
  const mostUses = Math.max(0, ...kpis.usesPerDay.map((day) => day.uses));
  return (
    <>
      <div className="panel">
        <h2>
          {kpis.from} to {kpis.to} (UTC)
        </h2>
        <dl className="figures">
          <div>
            <dt>Fleet availability</dt>
            <dd>{percent(kpis.fleet.availability)}</dd>
            <dd className="muted">Availability target: {kpis.availabilityTarget.toFixed(1)} %</dd>
          </div>
          <div>
            <dt>Fleet utilization</dt>
            <dd>{percent(kpis.fleet.utilization)}</dd>
          </div>
          <div>
            <dt>Total uses</dt>
            <dd>{uses}</dd>
          </div>
          <div>
            <dt>Average time to repair</dt>
            {kpis.averageTimeToRepairHours === null ? (
              <>
                <dd>{NO_DATA}</dd>
                <dd className="muted">No ticket closed in the period</dd>
              </>
            ) : (
              <dd>{kpis.averageTimeToRepairHours.toFixed(1)} hours</dd>
            )}
          </div>
        </dl>
      </div>

      <div className="kpi-tables">
        <div className="panel panel-table">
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
                  <tr key={hub.hubId}>
                    <td>{hub.code}</td>
                    <td>{hub.name}</td>
                    <td>
                      {percent(hub.availability)}
                      {hub.availability !== null && (
                        <Bar
                          value={hub.availability}
                          max={100}
                          tone={hub.belowSla ? "warn" : "plain"}
                          target={kpis.availabilityTarget}
                        />
                      )}
                    </td>
                    <td>
                      {percent(hub.utilization)}
                      {hub.utilization !== null && <Bar value={hub.utilization} max={100} />}
                    </td>
                    <td>
                      <Chip tone={hub.belowSla ? "bad" : "good"}>
                        {hub.belowSla ? "Below the SLA" : "Compliant"}
                      </Chip>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
        </div>
        <div className="panel panel-table">
          <h2 id="kpi-uses-title">Uses per day</h2>
          <TableScroll label="Uses per day">
            <table className="fleet-table uses-table" aria-labelledby="kpi-uses-title">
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
                    <td>
                      {day.uses}
                      <Bar value={day.uses} max={mostUses} />
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </TableScroll>
        </div>
      </div>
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
      className="panel form"
      aria-label="Service level"
      onSubmit={(event) => {
        event.preventDefault();
        void submit();
      }}
    >
      <h2>Service level</h2>
      <TextField
        id="kpi-target"
        label="New availability target (%)"
        inputMode="decimal"
        value={target}
        onChange={setTarget}
      />
      {error !== null && (
        <p role="alert" className="form-error">
          {error}
        </p>
      )}
      <button type="submit" className="button">
        Save target
      </button>
    </form>
  );
}

function metricText(value: number | null, unit: string): string {
  return value === null ? NO_DATA : `${value} ${unit}`;
}

function metRow(name: string, metric: Metric) {
  let status = NO_DATA;
  let tone: Tone = "idle";
  if (metric.met !== null) {
    status = metric.met ? "Met" : "Not met";
    tone = metric.met ? "good" : "bad";
  }
  return (
    <tr key={name}>
      <td>{name}</td>
      <td>{metricText(metric.value, metric.unit)}</td>
      <td>{metricText(metric.slo, metric.unit)}</td>
      <td>
        <Chip tone={tone}>{status}</Chip>
      </td>
    </tr>
  );
}

function TechnicalSection({ kpis }: { kpis: TechnicalKpis }) {
  return (
    <div className="panel panel-table">
      <h2 id="kpi-technical-title">Technical metrics</h2>
      <p className="muted">
        Measured since <time dateTime={kpis.since}>{new Date(kpis.since).toLocaleString()}</time>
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
    </div>
  );
}
