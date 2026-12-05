import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { loadSession, saveSession } from "../auth/session";
import { renderApp } from "../test/renderApp";
import i18n from "../i18n";

vi.mock("../api/auth");

const session = { userId: "7c9e6679-7425-40de-944b-e07fc1f90ae7", accessToken: "token-for-ana" };

describe("home page", () => {
  it("sends a visitor without a session to the login", () => {
    renderApp("/");

    expect(screen.getByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(getProfile).not.toHaveBeenCalled();
  });

  it("sends an unknown address to the login when there is no session", () => {
    renderApp("/no-such-page");

    expect(screen.getByRole("heading", { name: "Log in" })).toBeInTheDocument();
  });

  it("greets the tourist with the profile loaded with their token", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role: "END_USER",
    });
    renderApp("/");

    expect(await screen.findByRole("heading", { name: "Hello, Ana Sousa" })).toBeInTheDocument();
    expect(getProfile).toHaveBeenCalledWith(session.userId, "token-for-ana");
  });

  it.each([
    ["END_USER", true],
    ["OPERATOR", false],
  ])("offers buying a pass to a tourist only (%s)", async (role, offered) => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role,
    });
    renderApp("/");

    await screen.findByRole("heading", { name: "Hello, Ana Sousa" });
    const link = screen.queryByRole("link", { name: "Buy a pass" });
    if (offered) {
      expect(link).toHaveAttribute("href", "/passes/buy");
    } else {
      expect(link).not.toBeInTheDocument();
    }
  });

  it("forgets an expired session and asks to log in again", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockRejectedValue(new ApiError(401, {}));
    renderApp("/");

    expect(await screen.findByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(loadSession()).toBeNull();
  });

  it("logs out", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role: "END_USER",
    });
    renderApp("/");

    await userEvent.setup().click(await screen.findByRole("button", { name: "Log out" }));

    expect(screen.getByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(loadSession()).toBeNull();
  });

  it("offers account management to an admin", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Marta Reis",
      email: "marta.reis@example.com",
      role: "ADMIN",
    });
    renderApp("/");

    expect(await screen.findByRole("link", { name: "Manage accounts" })).toHaveAttribute(
      "href",
      "/admin/users",
    );
  });

  it("does not offer account management to a tourist", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role: "END_USER",
    });
    renderApp("/");

    await screen.findByRole("heading", { name: "Hello, Ana Sousa" });
    expect(screen.queryByRole("link", { name: "Manage accounts" })).not.toBeInTheDocument();
  });

  it("offers fleet management to an operator", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Rui Costa",
      email: "rui.costa@example.com",
      role: "OPERATOR",
    });
    renderApp("/");

    expect(await screen.findByRole("link", { name: "Manage fleet" })).toHaveAttribute(
      "href",
      "/operator/fleet",
    );
    expect(screen.queryByRole("link", { name: "Manage accounts" })).not.toBeInTheDocument();
  });

  it.each(["OPERATOR", "ADMIN"])("offers the maintenance tickets to an %s", async (role) => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Rui Costa",
      email: "rui.costa@example.com",
      role,
    });
    renderApp("/");

    expect(await screen.findByRole("link", { name: "Maintenance tickets" })).toHaveAttribute(
      "href",
      "/operator/tickets",
    );
  });

  it.each(["OPERATOR", "ADMIN"])("offers the operator dashboard to an %s", async (role) => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Rui Costa",
      email: "rui.costa@example.com",
      role,
    });
    renderApp("/");

    expect(await screen.findByRole("link", { name: "Operator dashboard" })).toHaveAttribute(
      "href",
      "/operator/dashboard",
    );
  });

  it("offers their tickets to a field technician", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Tiago Lopes",
      email: "tiago.lopes@example.com",
      role: "OPERATOR",
      fieldTechnician: true,
    });
    renderApp("/");

    expect(await screen.findByRole("link", { name: "My tickets" })).toHaveAttribute(
      "href",
      "/technician/tickets",
    );
  });

  it("does not offer technician tickets to an operator who is not a field technician", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Rui Costa",
      email: "rui.costa@example.com",
      role: "OPERATOR",
      fieldTechnician: false,
    });
    renderApp("/");

    await screen.findByRole("heading", { name: "Hello, Rui Costa" });
    expect(screen.queryByRole("link", { name: "My tickets" })).not.toBeInTheDocument();
  });

  it("does not offer the maintenance tickets to a tourist", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role: "END_USER",
    });
    renderApp("/");

    await screen.findByRole("heading", { name: "Hello, Ana Sousa" });
    expect(screen.queryByRole("link", { name: "Maintenance tickets" })).not.toBeInTheDocument();
  });

  it("does not offer fleet management to a tourist", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role: "END_USER",
    });
    renderApp("/");

    await screen.findByRole("heading", { name: "Hello, Ana Sousa" });
    expect(screen.queryByRole("link", { name: "Manage fleet" })).not.toBeInTheDocument();
  });

  it.each(["END_USER", "OPERATOR", "CLIENT_MANAGER", "ADMIN"])(
    "offers the vehicle search to a %s",
    async (role) => {
      saveSession(session);
      vi.mocked(getProfile).mockResolvedValue({
        id: session.userId,
        name: "Ana Sousa",
        email: "ana.sousa@example.com",
        role,
      });
      renderApp("/");

      await screen.findByRole("heading", { name: "Hello, Ana Sousa" });
      expect(screen.getByRole("link", { name: "Find a vehicle" })).toHaveAttribute(
        "href",
        "/vehicles/search",
      );
    },
  );

  /** US07: the tourist's dashboard of rides and charges. */
  it("offers the tourist their rides", async () => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role: "END_USER",
    });
    renderApp("/");

    await screen.findByRole("heading", { name: "Hello, Ana Sousa" });
    expect(screen.getByRole("link", { name: "My rides" })).toHaveAttribute("href", "/bookings");
  });

  it.each(["CLIENT_MANAGER", "ADMIN"])("offers client management to a %s", async (role) => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Mara Silva",
      email: "mara.silva@example.com",
      role,
    });
    renderApp("/");

    await screen.findByRole("heading", { name: "Hello, Mara Silva" });
    expect(screen.getByRole("link", { name: "Manage the service" })).toHaveAttribute(
      "href",
      "/client",
    );
    expect(screen.getByRole("link", { name: "Service KPIs" })).toHaveAttribute(
      "href",
      "/client/kpis",
    );
  });

  it.each(["END_USER", "OPERATOR"])("does not offer client management to a %s", async (role) => {
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role,
    });
    renderApp("/");

    await screen.findByRole("heading", { name: "Hello, Ana Sousa" });
    expect(screen.queryByRole("link", { name: "Manage the service" })).not.toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "Service KPIs" })).not.toBeInTheDocument();
  });
});

/** US16: the tourist's home page in their own language. */
describe("home page in Portuguese", () => {
  it("greets the tourist and offers their actions in Portuguese", async () => {
    await i18n.changeLanguage("pt");
    saveSession(session);
    vi.mocked(getProfile).mockResolvedValue({
      id: session.userId,
      name: "Ana Sousa",
      email: "ana.sousa@example.com",
      role: "END_USER",
    });
    renderApp("/");

    expect(await screen.findByRole("heading", { name: "Olá, Ana Sousa" })).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "Encontrar um veículo" })).toBeInTheDocument();
  });
});
