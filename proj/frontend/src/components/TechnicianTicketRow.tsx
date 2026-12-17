import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError } from "../api/client";
import { closeTicket, startTicket, type TechnicianTicket } from "../api/maintenance";
import { formatWhen } from "../i18n/format";
import { WORK_DONE_MAX } from "../pages/ticketLabels";
import { Chip, TICKET_TONES } from "./Chip";

interface TechnicianTicketRowProps {
  ticket: TechnicianTicket;
  token: string;
  onChanged: () => void;
}

/** "hub-03 · Canal Central" at a hub, otherwise the last known position, else null. */
function whereIs(ticket: TechnicianTicket): string | null {
  if (ticket.hubCode !== null) {
    return `${ticket.hubCode} · ${ticket.hubName}`;
  }
  if (ticket.latitude !== null && ticket.longitude !== null) {
    return `${ticket.latitude}, ${ticket.longitude}`;
  }
  return null;
}

/**
 * One of the field technician's tickets (US11): Start while Assigned, then Close with the work done
 * while InProgress (BR20). A late ticket is marked "Late" (BR19). The server stays the authority:
 * it refuses another technician's ticket and a blank work done.
 */
export function TechnicianTicketRow({ ticket, token, onChanged }: TechnicianTicketRowProps) {
  const { t, i18n } = useTranslation();
  const [workDone, setWorkDone] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const workId = `work-done-${ticket.id}`;

  async function run(action: () => Promise<unknown>, onConflict: string, onInvalid: string) {
    setBusy(true);
    setError(null);
    try {
      await action();
      onChanged();
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 403) {
        setError(t("technician.notTheirTicket"));
      } else if (failure instanceof ApiError && failure.status === 409) {
        setError(onConflict);
      } else if (failure instanceof ApiError && failure.status === 400) {
        setError(onInvalid);
      } else {
        setError(t("common.genericError"));
      }
    } finally {
      setBusy(false);
    }
  }

  const start = () =>
    run(
      () => startTicket(ticket.id, token),
      t("technician.cannotStart"),
      t("common.genericError"),
    );
  const close = () =>
    run(
      () => closeTicket(ticket.id, workDone, token),
      t("technician.cannotClose"),
      t("technician.workDoneMissing"),
    );

  return (
    <tr>
      <td>{ticket.vehicleCode}</td>
      <td>
        <strong>{ticket.faultCode}</strong>
        {ticket.description && <p className="muted">{ticket.description}</p>}
      </td>
      <td>{whereIs(ticket) ?? t("technician.unknown")}</td>
      <td>
        <time dateTime={ticket.slaDeadline}>{formatWhen(ticket.slaDeadline, i18n.language)}</time>
        {ticket.breached && <Chip tone="bad">{t("staff.late")}</Chip>}
      </td>
      <td>
        <Chip tone={TICKET_TONES[ticket.state]}>{t(`ticketState.${ticket.state}`)}</Chip>
      </td>
      <td>
        {ticket.state === "ASSIGNED" && (
          <button
            type="button"
            className="button button-small"
            disabled={busy}
            onClick={() => void start()}
          >
            {t("technician.start")}
          </button>
        )}
        {ticket.state === "IN_PROGRESS" && (
          <span className="row-actions">
            <label htmlFor={workId} className="visually-hidden">
              {t("technician.workDone")}
            </label>
            <textarea
              id={workId}
              value={workDone}
              maxLength={WORK_DONE_MAX}
              rows={2}
              placeholder={t("technician.workDone")}
              onChange={(event) => setWorkDone(event.target.value)}
            />
            <button
              type="button"
              className="button button-small"
              disabled={busy || workDone.trim() === ""}
              onClick={() => void close()}
            >
              {t("technician.close")}
            </button>
          </span>
        )}
        {error && (
          <p role="alert" className="field-error">
            {error}
          </p>
        )}
      </td>
    </tr>
  );
}
