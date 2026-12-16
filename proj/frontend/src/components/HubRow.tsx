import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError } from "../api/client";
import { changeCapacity, type Hub } from "../api/fleet";
import { parseNumber } from "../pages/fleetLabels";
import { Bar } from "./Bar";

interface HubRowProps {
  hub: Hub;
  token: string;
  onChanged: () => void;
}

/** One hub in the operator's table: vehicles held against capacity, and the capacity to edit. */
export function HubRow({ hub, token, onChanged }: HubRowProps) {
  const { t } = useTranslation();
  const [capacity, setCapacity] = useState(String(hub.capacity));
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  // Show the saved capacity again when the list is reloaded with a new one. Done while rendering,
  // not in an effect: an effect also ran on mount and, when it ran late, wrote the saved value back
  // over what the user had started typing ("10" + "20" became "1020").
  const [savedCapacity, setSavedCapacity] = useState(hub.capacity);
  if (hub.capacity !== savedCapacity) {
    setSavedCapacity(hub.capacity);
    setCapacity(String(hub.capacity));
  }

  async function save() {
    setBusy(true);
    setError(null);
    try {
      await changeCapacity(hub.id, parseNumber(capacity), token);
      onChanged();
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409) {
        setError(t("fleet.capacityBelowHeld"));
      } else if (failure instanceof ApiError && failure.status === 400) {
        setError(t("fleet.capacityInvalid"));
      } else {
        setError(t("common.genericError"));
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <tr>
      <th scope="row">{hub.code}</th>
      <td>{hub.name}</td>
      <td>
        {t("fleet.heldOf", { held: hub.vehiclesHeld, capacity: hub.capacity })}
        <Bar value={hub.vehiclesHeld} max={hub.capacity} />
      </td>
      <td>
        <div className="row-actions">
          <input
            className="inline-input"
            aria-label={t("fleet.capacityOf", { code: hub.code })}
            inputMode="numeric"
            value={capacity}
            onChange={(event) => setCapacity(event.target.value)}
          />
          <button
            type="button"
            className="button button-small"
            disabled={busy}
            onClick={() => void save()}
          >
            {t("staff.save")}
          </button>
        </div>
        {error && (
          <p role="alert" className="field-error">
            {error}
          </p>
        )}
      </td>
    </tr>
  );
}
