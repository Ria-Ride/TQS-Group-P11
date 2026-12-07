import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { TableScroll } from "./TableScroll";

function renderVehicles() {
  render(
    <TableScroll label="Vehicles">
      <table aria-label="Vehicles">
        <tbody>
          <tr>
            <td>EB-01</td>
          </tr>
        </tbody>
      </table>
    </TableScroll>,
  );
}

/** T8: a wide table scrolls inside this box on a phone; keyboard and screen reader users get it too. */
describe("TableScroll", () => {
  it("is a region named after its table, so screen readers announce what it holds", () => {
    renderVehicles();

    expect(screen.getByRole("region", { name: "Vehicles" })).toContainElement(
      screen.getByRole("table", { name: "Vehicles" }),
    );
  });

  it("takes the focus with the Tab key, so the arrow keys can scroll it", async () => {
    renderVehicles();

    await userEvent.tab();

    expect(screen.getByRole("region", { name: "Vehicles" })).toHaveFocus();
  });
});