import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import type { PassType } from "../api/passes";
import { PassTypeRow } from "./PassTypeRow";

vi.mock("../api/backoffice");

const day: PassType = {
  id: "7a1e0000-0000-4000-8000-000000000001",
  code: "DAY",
  name: "Day pass",
  price: "10.00",
  currency: "EUR",
  validityDays: 1,
  vehicleTypes: ["E_BIKE", "E_SCOOTER"],
};

function row(passType: PassType) {
  return (
    <table>
      <tbody>
        <PassTypeRow passType={passType} token="token" onChanged={() => {}} />
      </tbody>
    </table>
  );
}

describe("pass type row", () => {
  it("shows the saved price and days", () => {
    render(row(day));

    expect(screen.getByLabelText("Price of DAY")).toHaveValue("10.00");
    expect(screen.getByLabelText("Days of DAY")).toHaveValue("1");
  });

  /** The list was reloaded with values changed elsewhere: the fields follow them. */
  it("shows the new saved values when the pass type is reloaded with other ones", async () => {
    const user = userEvent.setup();
    const { rerender } = render(row(day));
    const price = screen.getByLabelText("Price of DAY");
    await user.clear(price);
    await user.type(price, "11.00");

    rerender(row({ ...day, price: "12.50", validityDays: 2 }));

    expect(price).toHaveValue("12.50");
    expect(screen.getByLabelText("Days of DAY")).toHaveValue("2");
  });

  /** A reload that brings the same values keeps what the user is typing (no "10.0012.50"). */
  it("keeps what the user typed when the pass type is reloaded with the same values", async () => {
    const user = userEvent.setup();
    const { rerender } = render(row(day));
    const price = screen.getByLabelText("Price of DAY");
    await user.clear(price);
    await user.type(price, "12.50");

    rerender(row({ ...day }));

    expect(price).toHaveValue("12.50");
  });
}
);