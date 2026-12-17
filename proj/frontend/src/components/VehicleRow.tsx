import { useState } from "react";
import type { TFunction } from "i18next";
import { useTranslation } from "react-i18next";
import { ApiError } from "../api/client";
import {
  transition,
  vehicleHistory,
  type Hub,
  type StateChange,
  type Vehicle,
  type VehicleAction,
} from "../api/fleet";
import { formatWhen } from "../i18n/format";
import { ACTIONS_BY_STATE, hubLabel } from "../pages/fleetLabels";
import { Chip, VEHICLE_TONES } from "./Chip";

interface VehicleRowProps {
  vehicle: Vehicle;
  hubs: Hub[];
  token: string;
  onChanged: () => void;
}

function describe(change: StateChange, t: TFunction): string {
  const from = change.from === null ? t("fleet.newState") : t(`vehicleState.${change.from}`);
  return `${from} → ${t(`vehicleState.${change.to}`)}`;
}

/**
 * One vehicle in the operator's table, with the actions its state allows (BR16). Retiring asks
 * first, because no transition leads out of Retired.
 */
export function VehicleRow({ vehicle, hubs, token, onChanged }: VehicleRowProps) {
  const { t, i18n } = useTranslation();
  const [chosenHub, setChosenHub] = useState("");
  const [confirmingRetire, setConfirmingRetire] = useState(false);
  const [history, setHistory] = useState<StateChange[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const hub = hubs.find((candidate) => candidate.id === vehicle.hubId);
  const destination = hubs.some((h) => h.id === chosenHub) ? chosenHub : (hubs[0]?.id ?? "");

  async function run(action: VehicleAction) {
    setBusy(true);
    setError(null);
    setConfirmingRetire(false);
    try {
      if (action === "CONFIRM_ARRIVAL") {
        await transition(vehicle.id, action, token, destination);
      } else {
        await transition(vehicle.id, action, token);
      }
      setHistory(null);
      onChanged();
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 409 && failure.fieldErrors.hubId) {
        setError(t("staff.hubFull"));
      } else if (failure instanceof ApiError && failure.status === 409) {
        setError(t("fleet.transitionRefused"));
      } else {
        setError(t("common.genericError"));
      }
    } finally {
      setBusy(false);
    }
  }

  async function toggleHistory() {
    if (history !== null) {
      setHistory(null);
      return;
    }
    setError(null);
    try {
      setHistory(await vehicleHistory(vehicle.id, token));
    } catch {
      setError(t("common.genericError"));
    }
  }

  function actionButton(action: VehicleAction) {
    if (action === "RETIRE") {
      return (
        <button
          key={action}
          type="button"
          className="button button-secondary button-small"
          disabled={busy}
          onClick={() => setConfirmingRetire(true)}
        >
          {t("vehicleAction.RETIRE")}
        </button>
      );
    }
    if (action === "CONFIRM_ARRIVAL") {
      return (
        <span key={action} className="row-actions">
          <select
            aria-label={t("fleet.destinationOf", { code: vehicle.code })}
            value={destination}
            onChange={(event) => setChosenHub(event.target.value)}
          >
            {hubs.map((option) => (
              <option key={option.id} value={option.id}>
                {hubLabel(option)}
              </option>
            ))}
          </select>
          <button
            type="button"
            className="button button-small"
            disabled={busy || hubs.length === 0}
            onClick={() => void run(action)}
          >
            {t("vehicleAction.CONFIRM_ARRIVAL")}
          </button>
        </span>
      );
    }
    return (
      <button
        key={action}
        type="button"
        className="button button-small"
        disabled={busy}
        onClick={() => void run(action)}
      >
        {t(`vehicleAction.${action}`)}
      </button>
    );
  }

  return (
    <tr>
      <th scope="row">{vehicle.code}</th>
      <td>{t(`vehicleType.${vehicle.type}`)}</td>
      <td>
        <Chip tone={VEHICLE_TONES[vehicle.state]}>{t(`vehicleState.${vehicle.state}`)}</Chip>
      </td>
      <td>{hub ? hub.code : "—"}</td>
      <td>
        {confirmingRetire ? (
          <div className="row-actions">
            <span>{t("fleet.retireConfirm", { code: vehicle.code })}</span>
            <button
              type="button"
              className="button button-small button-danger"
              disabled={busy}
              onClick={() => void run("RETIRE")}
            >
              {t("fleet.yesRetire")}
            </button>
            <button
              type="button"
              className="button button-secondary button-small"
              onClick={() => setConfirmingRetire(false)}
            >
              {t("staff.cancel")}
            </button>
          </div>
        ) : (
          <div className="row-actions">
            {ACTIONS_BY_STATE[vehicle.state].map(actionButton)}
            <button
              type="button"
              className="button button-secondary button-small"
              aria-expanded={history !== null}
              onClick={() => void toggleHistory()}
            >
              {t("fleet.history")}
            </button>
          </div>
        )}
        {error && (
          <p role="alert" className="field-error">
            {error}
          </p>
        )}
        {history !== null && (
          <ol className="history" aria-label={t("fleet.historyOf", { code: vehicle.code })}>
            {history.map((change, index) => (
              <li key={index}>
                {describe(change, t)}{" "}
                <time dateTime={change.at}>{formatWhen(change.at, i18n.language)}</time>
              </li>
            ))}
          </ol>
        )}
      </td>
    </tr>
  );
}
