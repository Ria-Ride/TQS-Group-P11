import { afterEach, beforeEach, describe, expect, it, vi, type Mock } from "vitest";
import { changeServiceLevel, getBusinessKpis, getTechnicalKpis } from "./kpis";

const HUB_ID = "2b3c4d5e-0000-4000-8000-000000000101";

let fetchMock: Mock;

beforeEach(() => {
  fetchMock = vi.fn().mockResolvedValue(
    new Response("{}", {
      status: 200,
      headers: { "Content-Type": "application/json" },
    }),
  );
  vi.stubGlobal("fetch", fetchMock);
});

afterEach(() => {
  vi.unstubAllGlobals();
});

function sentRequest() {
  expect(fetchMock).toHaveBeenCalledOnce();
  const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit];
  const headers = init.headers as Record<string, string>;
  return {
    url,
    method: init.method,
    body: typeof init.body === "string" ? JSON.parse(init.body) : undefined,
    authorization: headers.Authorization,
  };
}

describe("KPI API (US15)", () => {
  it("asks for the default period when no dates are given", async () => {
    await getBusinessKpis({}, "cm-token");

    expect(sentRequest()).toEqual({
      url: "/api/kpis",
      method: "GET",
      body: undefined,
      authorization: "Bearer cm-token",
    });
  });

  it("asks for a period and a hub", async () => {
    await getBusinessKpis({ from: "2026-11-10", to: "2026-11-12", hubId: HUB_ID }, "cm-token");

    expect(sentRequest().url).toBe(`/api/kpis?from=2026-11-10&to=2026-11-12&hubId=${HUB_ID}`);
  });

  it("reads the technical metrics", async () => {
    await getTechnicalKpis("cm-token");

    expect(sentRequest().url).toBe("/api/kpis/technical");
  });

  it("changes the availability target", async () => {
    await changeServiceLevel("95.0", "cm-token");

    expect(sentRequest()).toEqual({
      url: "/api/service-level",
      method: "PUT",
      body: { availabilityTarget: "95.0" },
      authorization: "Bearer cm-token",
    });
  });
});
