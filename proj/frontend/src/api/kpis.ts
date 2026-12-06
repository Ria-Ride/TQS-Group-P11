import { requestJson } from "./client";

/** BR22: percentages with one decimal; null means no counted time in the period (no data). */
export interface Rates {
  availability: number | null;
  utilization: number | null;
}

/** BR22: one hub over the period, and whether its availability is under the target. */
export interface HubKpis extends Rates {
  hubId: string;
  code: string;
  name: string;
  belowSla: boolean;
}

/**
 * US15: the business KPIs of a period of UTC days, both ends included. averageTimeToRepairHours
 * is null when no ticket was closed in the period.
 */
export interface BusinessKpis {
  from: string;
  to: string;
  availabilityTarget: number;
  fleet: Rates;
  hubs: HubKpis[];
  usesPerDay: { day: string; uses: number }[];
  averageTimeToRepairHours: number | null;
}

/** One technical metric and its SLO; value and met are null until something is measured. */
export interface Metric {
  value: number | null;
  slo: number;
  unit: string;
  met: boolean | null;
}

/** US15: the technical metrics, measured since `since` (when the backend started). */
export interface TechnicalKpis {
  since: string;
  apiLatencyP95: Metric;
  errorRate: Metric;
  telemetryLag: Metric;
}

/** Days as yyyy-mm-dd; without from and to the backend gives the last 7 days. */
export interface KpiQuery {
  from?: string;
  to?: string;
  hubId?: string;
}

export interface ServiceLevel {
  availabilityTarget: number;
}

export function getBusinessKpis(query: KpiQuery, token: string): Promise<BusinessKpis> {
  const params = new URLSearchParams();
  if (query.from) params.set("from", query.from);
  if (query.to) params.set("to", query.to);
  if (query.hubId) params.set("hubId", query.hubId);
  const search = params.toString();
  return requestJson<BusinessKpis>(search ? `/kpis?${search}` : "/kpis", {
    token,
  });
}

export function getTechnicalKpis(token: string): Promise<TechnicalKpis> {
  return requestJson<TechnicalKpis>("/kpis/technical", { token });
}

/** The target is sent as typed ("95.0"), so the backend sees exactly the decimals given. */
export function changeServiceLevel(target: string, token: string): Promise<ServiceLevel> {
  return requestJson<ServiceLevel>("/service-level", {
    method: "PUT",
    body: { availabilityTarget: target },
    token,
  });
}
