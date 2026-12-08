import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { getProfile, type UserProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { listAccounts } from "../api/admin";
import { loadSession, saveSession } from "../auth/session";
import i18n from "../i18n";
import { renderApp } from "../test/renderApp";

vi.mock("../api/auth");
vi.mock("../api/admin");

const SESSION = { userId: "7c9e6679-7425-40de-944b-e07fc1f90ae7", accessToken: "token-for-ana" };

function openAs(role: string, overrides: Partial<UserProfile> = {}, path = "/") {
  saveSession(SESSION);
  vi.mocked(getProfile).mockResolvedValue({
    id: SESSION.userId,
    name: "Ana Sousa",
    email: "ana.sousa@example.com",
    role,
    fieldTechnician: false,
    ...overrides,
  });
  renderApp(path);
}

async function menu() {
  // The role's own links come with the profile, at the same time as the greeting.
  await screen.findByRole("heading", { level: 1, name: "Hello, Ana Sousa" });
  return within(screen.getByRole("navigation", { name: "Main menu" }));
}

describe("main menu", () => {
  it.each([
    ["END_USER", false, ["/", "/vehicles/search", "/passes/buy", "/bookings"]],
    [
      "OPERATOR",
      false,
      ["/", "/operator/dashboard", "/operator/fleet", "/operator/tickets", "/vehicles/search"],
    ],
    [
      "OPERATOR",
      true,
      [
        "/",
        "/operator/dashboard",
        "/operator/fleet",
        "/operator/tickets",
        "/technician/tickets",
        "/vehicles/search",
      ],
    ],
    ["CLIENT_MANAGER", false, ["/", "/client", "/client/kpis", "/vehicles/search"]],
    [
      "ADMIN",
      false,
      [
        "/",
        "/operator/dashboard",
        "/operator/fleet",
        "/operator/tickets",
        "/client",
        "/client/kpis",
        "/admin/users",
        "/vehicles/search",
      ],
    ],
  ])("links a %s (technician: %s) to their pages only", async (role, fieldTechnician, paths) => {
    openAs(role, { fieldTechnician });

    const links = (await menu()).getAllByRole("link");
    expect(links.map((link) => link.getAttribute("href"))).toEqual(paths);
  });

  it("marks the page that is open, and follows a click to another one", async () => {
    vi.mocked(listAccounts).mockResolvedValue([]);
    openAs("ADMIN");
    const nav = await menu();
    expect(nav.getByRole("link", { name: "Home" })).toHaveAttribute("aria-current", "page");

    await userEvent.setup().click(nav.getByRole("link", { name: "Accounts" }));

    expect(await screen.findByRole("heading", { name: "Manage accounts" })).toBeInTheDocument();
    expect(nav.getByRole("link", { name: "Accounts" })).toHaveAttribute("aria-current", "page");
    expect(nav.getByRole("link", { name: "Home" })).not.toHaveAttribute("aria-current");
  });

  it("is in the tourist's language", async () => {
    await i18n.changeLanguage("pt");
    openAs("END_USER");

    await screen.findByRole("heading", { name: "Olá, Ana Sousa" });
    const nav = within(screen.getByRole("navigation", { name: "Menu principal" }));
    expect(nav.getByRole("link", { name: "Viagens" })).toHaveAttribute("href", "/bookings");
  });

  it("still offers home and logging out when the profile cannot be loaded", async () => {
    saveSession(SESSION);
    vi.mocked(getProfile).mockRejectedValue(new ApiError(500, {}));
    renderApp("/");

    expect(await screen.findByRole("alert")).toHaveTextContent("Something went wrong");
    expect(screen.getByRole("link", { name: "Home" })).toBeInTheDocument();
    await userEvent.setup().click(screen.getByRole("button", { name: "Log out" }));
    expect(screen.getByRole("heading", { name: "Log in" })).toBeInTheDocument();
    expect(loadSession()).toBeNull();
  });

  it("offers the language on translated pages, not on the English-only staff pages", async () => {
    vi.mocked(listAccounts).mockResolvedValue([]);
    openAs("ADMIN");
    const nav = await menu();
    expect(screen.getByLabelText("Language")).toBeInTheDocument();

    await userEvent.setup().click(nav.getByRole("link", { name: "Accounts" }));

    await screen.findByRole("heading", { name: "Manage accounts" });
    expect(screen.queryByLabelText("Language")).not.toBeInTheDocument();
  });

  it("is not shown to a visitor who is not logged in", () => {
    renderApp("/login");

    expect(screen.queryByRole("navigation")).not.toBeInTheDocument();
  });
});
