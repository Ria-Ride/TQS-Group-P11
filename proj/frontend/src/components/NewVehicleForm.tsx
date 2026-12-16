import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, type FieldErrors } from "../api/client";
import { registerVehicle, type Hub, type VehicleType } from "../api/fleet";
import { hubLabel, VEHICLE_TYPES } from "../pages/fleetLabels";
import { friendlyFieldErrors } from "../pages/messages";
import { TextField } from "./TextField";

interface NewVehicleFormProps {
  hubs: Hub[];
  token: string;
  onCreated: () => void;
}

/** US08: an operator registers a vehicle at a hub with a free slot; it starts Deactivated (BR14). */
export function NewVehicleForm({ hubs, token, onCreated }: NewVehicleFormProps) {
  const { t } = useTranslation();
  const [code, setCode] = useState("");
  const [type, setType] = useState<VehicleType>("E_BIKE");
  const [chosenHub, setChosenHub] = useState("");
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  // The first hub until the operator chooses another (or if the chosen one disappeared).
  const hubId = hubs.some((hub) => hub.id === chosenHub) ? chosenHub : (hubs[0]?.id ?? "");

  async function submit() {
    setSubmitting(true);
    setFieldErrors({});
    setFormError(null);
    try {
      await registerVehicle({ code, type, hubId }, token);
      setCode("");
      onCreated();
    } catch (error) {
      if (error instanceof ApiError && error.status === 400) {
        setFieldErrors(
          friendlyFieldErrors(error.fieldErrors, {
            code: t("staff.codeInvalid"),
            type: t("fleet.typeMissing"),
            hubId: t("fleet.hubMissing"),
          }),
        );
      } else if (error instanceof ApiError && error.status === 409 && error.fieldErrors.hubId) {
        setFieldErrors({ hubId: t("staff.hubFull") });
      } else if (error instanceof ApiError && error.status === 409) {
        setFieldErrors({ code: t("staff.codeInUse") });
      } else {
        setFormError(t("common.genericError"));
      }
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <form
      className="panel form form-grid"
      aria-labelledby="new-vehicle-title"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void submit();
      }}
    >
      <h3 id="new-vehicle-title">{t("fleet.newVehicle")}</h3>
      {hubs.length === 0 && <p className="muted">{t("fleet.hubFirst")}</p>}
      {formError && (
        <p role="alert" className="form-error">
          {formError}
        </p>
      )}
      <TextField
        id="vehicle-code"
        label={t("staff.code")}
        value={code}
        onChange={setCode}
        error={fieldErrors.code}
      />
      <div className="field">
        <label htmlFor="vehicle-type">{t("staff.type")}</label>
        <select
          id="vehicle-type"
          value={type}
          onChange={(event) => setType(event.target.value as VehicleType)}
        >
          {VEHICLE_TYPES.map((option) => (
            <option key={option} value={option}>
              {t(`vehicleType.${option}`)}
            </option>
          ))}
        </select>
      </div>
      <div className="field">
        <label htmlFor="vehicle-hub">{t("staff.hub")}</label>
        <select
          id="vehicle-hub"
          value={hubId}
          disabled={hubs.length === 0}
          aria-invalid={fieldErrors.hubId ? true : undefined}
          aria-describedby={fieldErrors.hubId ? "vehicle-hub-error" : undefined}
          onChange={(event) => setChosenHub(event.target.value)}
        >
          {hubs.map((hub) => (
            <option key={hub.id} value={hub.id}>
              {hubLabel(hub)}
            </option>
          ))}
        </select>
        {fieldErrors.hubId && (
          <p id="vehicle-hub-error" className="field-error">
            {fieldErrors.hubId}
          </p>
        )}
      </div>
      <button type="submit" className="button" disabled={submitting || hubs.length === 0}>
        {t("fleet.registerVehicle")}
      </button>
    </form>
  );
}
