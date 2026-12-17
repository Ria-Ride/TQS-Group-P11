import { useState } from "react";
import { useTranslation } from "react-i18next";
import { ApiError } from "../api/client";
import { assignTicket, type Technician, type Ticket } from "../api/maintenance";
import { formatWhen } from "../i18n/format";
import { ASSIGNABLE_STATES } from "../pages/ticketLabels";
import { Chip, TICKET_TONES } from "./Chip";

interface TicketRowProps {
  ticket: Ticket;
  /** The code of the ticket's vehicle; its id when the vehicle is not in the fleet list. */
  vehicleCode: string;
  technicians: Technician[];
  token: string;
  onChanged: () => void;
}

/**
 * One open ticket in the operator's table (US10), with the choice of a field technician while the
 * work has not started (BR20). The server stays the authority: it refuses anyone else.
 */
export function TicketRow({ ticket, vehicleCode, technicians, token, onChanged }: TicketRowProps) {
  const { t, i18n } = useTranslation();
  const [chosen, setChosen] = useState(ticket.technicianId ?? "");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const technician = technicians.find((candidate) => candidate.id === ticket.technicianId);
  const assignable = ASSIGNABLE_STATES.includes(ticket.state);

  async function assign() {
    setBusy(true);
    setError(null);
    try {
      await assignTicket(ticket.id, chosen, token);
      onChanged();
    } catch (failure) {
      if (failure instanceof ApiError && failure.status === 400) {
        setError(t("tickets.notATechnician"));
      } else if (failure instanceof ApiError && failure.status === 409) {
        setError(t("tickets.workStarted"));
      } else {
        setError(t("common.genericError"));
      }
    } finally {
      setBusy(false);
    }
  }

  return (
    <tr>
      <td>{vehicleCode}</td>
      <td>
        <strong>{ticket.faultCode}</strong>
        {ticket.description && <p className="muted">{ticket.description}</p>}
      </td>
      <td>{ticket.automatic ? t("tickets.telemetry") : t("tickets.operator")}</td>
      <td>
        <Chip tone={TICKET_TONES[ticket.state]}>{t(`ticketState.${ticket.state}`)}</Chip>
      </td>
      <td>
        <time dateTime={ticket.slaDeadline}>{formatWhen(ticket.slaDeadline, i18n.language)}</time>
      </td>
      <td>{technician?.name ?? (ticket.technicianId === null ? t("staff.notAssigned") : "—")}</td>
      <td>
        {assignable && (
          <span className="row-actions">
            <select
              aria-label={t("staff.technician")}
              value={chosen}
              disabled={busy || technicians.length === 0}
              onChange={(event) => setChosen(event.target.value)}
            >
              <option value="">{t("tickets.chooseTechnician")}</option>
              {technicians.map((option) => (
                <option key={option.id} value={option.id}>
                  {option.name}
                </option>
              ))}
            </select>
            <button
              type="button"
              className="button button-small"
              disabled={busy || chosen === "" || chosen === ticket.technicianId}
              onClick={() => void assign()}
            >
              {t("tickets.assign")}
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
