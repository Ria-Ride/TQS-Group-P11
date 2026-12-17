import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { changeRole, createAccount, listAccounts, setActive, type Account } from "../api/admin";
import { getProfile } from "../api/auth";
import { ApiError } from "../api/client";
import { saveSession } from "../auth/session";
import { renderApp } from "../test/renderApp";

vi.mock("../api/auth");
vi.mock("../api/admin");

const TOKEN = "token-for-marta";

const marta: Account = {
  id: "9f8e7d6c-5b4a-4321-8fed-cba987654321",
  name: "Marta Reis",
  email: "marta.reis@example.com",
  role: "ADMIN",
  fieldTechnician: false,
  active: true,
};

const rui: Account = {
  id: "4b1d6f2e-8a3c-4e5b-9d7f-1a2b3c4d5e6f",
  name: "Rui Costa",
  email: "rui.costa@example.com",
  role: "OPERATOR",
  fieldTechnician: false,
  active: true,
};

const ana: Account = {
  id: "c2e4a6b8-1d3f-4a5c-8e7f-9a0b1c2d3e4f",
  name: "Ana Matos",
  email: "ana.matos@example.com",
  role: "END_USER",
  fieldTechnician: false,
  active: true,
};

function openAs(role: Account["role"], accounts: Account[] = [marta, rui]) {
  saveSession({ userId: marta.id, accessToken: TOKEN });
  vi.mocked(getProfile).mockResolvedValue({
    id: marta.id,
    name: marta.name,
    email: marta.email,
    role,
  });
  vi.mocked(listAccounts).mockResolvedValue(accounts);
  renderApp("/admin/users");
}

async function rowOf(name: string) {
  return within(await screen.findByRole("row", { name: new RegExp(name) }));
}

type Row = Awaited<ReturnType<typeof rowOf>>;
type User = ReturnType<typeof userEvent.setup>;

/** Deactivating asks first (KAN-2397), so it takes the button and then the confirmation. */
async function deactivate(row: Row, user: User) {
  await user.click(row.getByRole("button", { name: "Deactivate" }));
  await user.click(row.getByRole("button", { name: "Yes, deactivate" }));
}

/** "Save" changes the role at once; "Deactivate" goes through the confirmation. */
async function press(button: string, row: Row, user: User) {
  if (button === "Deactivate") {
    await deactivate(row, user);
  } else {
    await user.click(row.getByRole("button", { name: button }));
  }
}

async function newAccountForm() {
  return within(await screen.findByRole("form", { name: "New account" }));
}

describe("account management page", () => {
  it("sends a visitor without a session to the login", () => {
    renderApp("/admin/users");

    expect(screen.getByRole("heading", { name: "Log in" })).toBeInTheDocument();
  });

  it("tells someone who is not an admin that they have no access", async () => {
    openAs("OPERATOR");

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "You do not have access to this page.",
    );
    expect(listAccounts).not.toHaveBeenCalled();
  });

  it("lists every account with the admin's token", async () => {
    openAs("ADMIN");

    expect(await screen.findByRole("row", { name: /Marta Reis/ })).toBeInTheDocument();
    expect(screen.getByRole("row", { name: /Rui Costa/ })).toBeInTheDocument();
    expect(listAccounts).toHaveBeenCalledWith(TOKEN);
  });

  it("creates an operator who is a field technician and shows them in the list", async () => {
    vi.mocked(createAccount).mockResolvedValue({ ...rui, fieldTechnician: true });
    openAs("ADMIN", [marta]);
    const user = userEvent.setup();
    const form = await newAccountForm();

    await user.type(form.getByLabelText("Name"), "Rui Costa");
    await user.type(form.getByLabelText("Email"), "rui.costa@example.com");
    await user.type(form.getByLabelText("Password"), "Passw0rd!");
    await user.selectOptions(form.getByLabelText("Role"), "Operator");
    await user.click(form.getByLabelText("Field technician"));
    await user.click(form.getByRole("button", { name: "Create account" }));

    expect(createAccount).toHaveBeenCalledWith(
      {
        name: "Rui Costa",
        email: "rui.costa@example.com",
        password: "Passw0rd!",
        role: "OPERATOR",
        fieldTechnician: true,
      },
      TOKEN,
    );
    expect(await screen.findByRole("row", { name: /Rui Costa/ })).toBeInTheDocument();
  });

  it("only lets an operator be a field technician (BR20)", async () => {
    openAs("ADMIN");
    const form = await newAccountForm();

    await userEvent.setup().selectOptions(form.getByLabelText("Role"), "Client manager");

    expect(form.getByLabelText("Field technician")).toBeDisabled();
  });

  it("shows a field the server refused next to it", async () => {
    vi.mocked(createAccount).mockRejectedValue(
      new ApiError(400, { email: "must be a well-formed email address" }),
    );
    openAs("ADMIN");
    const user = userEvent.setup();
    const form = await newAccountForm();

    await user.type(form.getByLabelText("Name"), "Rui Costa");
    await user.type(form.getByLabelText("Email"), "rui.costa");
    await user.click(form.getByRole("button", { name: "Create account" }));

    expect(await form.findByText("Enter a valid email.")).toBeInTheDocument();
    expect(form.getByLabelText("Email")).toHaveAccessibleDescription("Enter a valid email.");
  });

  it("says when the email is already in use", async () => {
    vi.mocked(createAccount).mockRejectedValue(new ApiError(409, {}));
    openAs("ADMIN");
    const form = await newAccountForm();

    await userEvent.setup().click(form.getByRole("button", { name: "Create account" }));

    expect(await form.findByText("This email is already in use.")).toBeInTheDocument();
  });

  it("changes the role of an account", async () => {
    vi.mocked(changeRole).mockResolvedValue({ ...rui, role: "CLIENT_MANAGER" });
    openAs("ADMIN");
    const user = userEvent.setup();
    const row = await rowOf("Rui Costa");

    await user.selectOptions(row.getByLabelText("Role for Rui Costa"), "Client manager");
    await user.click(row.getByRole("button", { name: "Save" }));

    expect(changeRole).toHaveBeenCalledWith(rui.id, "CLIENT_MANAGER", false, TOKEN);
    expect(row.getByLabelText("Role for Rui Costa")).toHaveValue("CLIENT_MANAGER");
  });

  it("deactivates an account once confirmed and offers to activate it again", async () => {
    vi.mocked(setActive).mockResolvedValue({ ...rui, active: false });
    openAs("ADMIN");
    const row = await rowOf("Rui Costa");

    await deactivate(row, userEvent.setup());

    expect(setActive).toHaveBeenCalledWith(rui.id, false, TOKEN);
    expect(await row.findByText("Inactive")).toBeInTheDocument();
    expect(row.getByRole("button", { name: "Activate" })).toBeInTheDocument();
  });

  /** KAN-2397: the bug was a tourist deactivated with one click, in the middle of a ride. */
  it("asks before deactivating and changes nothing when cancelled", async () => {
    openAs("ADMIN");
    const row = await rowOf("Rui Costa");
    const user = userEvent.setup();

    await user.click(row.getByRole("button", { name: "Deactivate" }));

    expect(
      row.getByText("Deactivate Rui Costa? They will no longer be able to log in."),
    ).toBeInTheDocument();
    expect(setActive).not.toHaveBeenCalled();

    await user.click(row.getByRole("button", { name: "Cancel" }));

    expect(row.getByRole("button", { name: "Deactivate" })).toBeInTheDocument();
    expect(setActive).not.toHaveBeenCalled();
  });

  it("activates an account without asking", async () => {
    vi.mocked(setActive).mockResolvedValue(rui);
    openAs("ADMIN", [marta, { ...rui, active: false }]);
    const row = await rowOf("Rui Costa");

    await userEvent.setup().click(row.getByRole("button", { name: "Activate" }));

    expect(setActive).toHaveBeenCalledWith(rui.id, true, TOKEN);
    expect(await row.findByText("Active")).toBeInTheDocument();
  });

  /** KAN-2396: nobody else could close those tickets (BR20). */
  it.each(["Save", "Deactivate"])(
    "explains why a technician with tickets in progress cannot be changed (%s)",
    async (button) => {
      const refusal = new ApiError(409, { tickets: "are in progress" });
      vi.mocked(changeRole).mockRejectedValue(refusal);
      vi.mocked(setActive).mockRejectedValue(refusal);
      openAs("ADMIN", [marta, { ...rui, fieldTechnician: true }]);
      const row = await rowOf("Rui Costa");

      await press(button, row, userEvent.setup());

      expect(await row.findByRole("alert")).toHaveTextContent(
        "This technician has tickets in progress. They must close them first.",
      );
    },
  );

  /** KAN-2397: only the tourist can end the ride (US06). */
  it.each(["Save", "Deactivate"])(
    "explains why a tourist with a ride in progress cannot be changed (%s)",
    async (button) => {
      const refusal = new ApiError(409, { ride: "is in progress" });
      vi.mocked(changeRole).mockRejectedValue(refusal);
      vi.mocked(setActive).mockRejectedValue(refusal);
      openAs("ADMIN", [marta, ana]);
      const row = await rowOf("Ana Matos");

      await press(button, row, userEvent.setup());

      expect(await row.findByRole("alert")).toHaveTextContent(
        "This tourist has a ride in progress. They must end it first.",
      );
      expect(row.getByText("Active")).toBeInTheDocument();
    },
  );

  it("offers no changes on admin accounts, which are managed in the database", async () => {
    openAs("ADMIN");
    const row = await rowOf("Marta Reis");

    expect(row.queryByRole("button")).not.toBeInTheDocument();
    expect(row.queryByRole("combobox")).not.toBeInTheDocument();
  });

  it("shows an error on the row when a change fails", async () => {
    vi.mocked(setActive).mockRejectedValue(new ApiError(500, {}));
    openAs("ADMIN");
    const row = await rowOf("Rui Costa");

    await deactivate(row, userEvent.setup());

    expect(await row.findByRole("alert")).toHaveTextContent(
      "Something went wrong. Please try again.",
    );
    expect(row.getByText("Active")).toBeInTheDocument();
  });
});