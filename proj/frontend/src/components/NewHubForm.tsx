import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError, type FieldErrors } from "../api/client";
import { registerHub } from "../api/fleet";
import { parseNumber } from "../pages/fleetLabels";
import { friendlyFieldErrors } from "../pages/messages";
import { TextField } from "./TextField";

interface NewHubFormProps {
  token: string;
  onCreated: () => void;
}

/** US08: an operator registers a hub with its position and capacity (BR14). */
export function NewHubForm({ token, onCreated }: NewHubFormProps) {
  const { t } = useTranslation();
  const [code, setCode] = useState("");
  const [name, setName] = useState("");
  const [latitude, setLatitude] = useState("");
  const [longitude, setLongitude] = useState("");
  const [capacity, setCapacity] = useState("");
  const [fieldErrors, setFieldErrors] = useState<FieldErrors>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function submit() {
    setSubmitting(true);
    setFieldErrors({});
    setFormError(null);
    try {
      await registerHub(
        {
          code,
          name,
          latitude: parseNumber(latitude),
          longitude: parseNumber(longitude),
          capacity: parseNumber(capacity),
        },
        token,
      );
      setCode("");
      setName("");
      setLatitude("");
      setLongitude("");
      setCapacity("");
      onCreated();
    } catch (error) {
      if (error instanceof ApiError && error.status === 400) {
        setFieldErrors(
          friendlyFieldErrors(error.fieldErrors, {
            code: t("staff.codeInvalid"),
            name: t("fleet.nameMissing"),
            latitude: t("fleet.latitudeInvalid"),
            longitude: t("fleet.longitudeInvalid"),
            capacity: t("fleet.capacityInvalid"),
          }),
        );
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
      className="panel form"
      aria-labelledby="new-hub-title"
      noValidate
      onSubmit={(event) => {
        event.preventDefault();
        void submit();
      }}
    >
      <h3 id="new-hub-title">{t("fleet.newHub")}</h3>
      {formError && (
        <p role="alert" className="form-error">
          {formError}
        </p>
      )}
      <TextField
        id="hub-code"
        label={t("staff.code")}
        value={code}
        onChange={setCode}
        error={fieldErrors.code}
      />
      <TextField
        id="hub-name"
        label={t("staff.name")}
        value={name}
        onChange={setName}
        error={fieldErrors.name}
      />
      <div className="field-pair">
        <TextField
          id="hub-latitude"
          label={t("fleet.latitude")}
          inputMode="decimal"
          value={latitude}
          onChange={setLatitude}
          error={fieldErrors.latitude}
        />
        <TextField
          id="hub-longitude"
          label={t("fleet.longitude")}
          inputMode="decimal"
          value={longitude}
          onChange={setLongitude}
          error={fieldErrors.longitude}
        />
      </div>
      <TextField
        id="hub-capacity"
        label={t("staff.capacity")}
        inputMode="numeric"
        value={capacity}
        onChange={setCapacity}
        error={fieldErrors.capacity}
      />
      <button type="submit" className="button" disabled={submitting}>
        {t("fleet.registerHub")}
      </button>
    </form>
  );
}
