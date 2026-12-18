import { useState } from "react";
import { changeRole, setActive, type Account, type Role } from "../api/admin";
import { ApiError } from "../api/client";
import { ASSIGNABLE_ROLES, ROLE_LABELS } from "../pages/roles";
import { GENERIC_ERROR } from "../pages/messages";
import { Chip } from "./Chip";

/** The changes the API refuses on a field (409), with what has to happen first. */
const REFUSALS: Record<string, string> = {
  tickets: "This technician has tickets in progress. They must close them first.", // KAN-2396
  ride: "This tourist has a ride in progress. They must end it first.", // KAN-2397
};

function messageFor(failure: unknown): string {
  if (failure instanceof ApiError) {
    const field = Object.keys(REFUSALS).find((name) => name in failure.fieldErrors);
    if (field !== undefined) {
      return REFUSALS[field];
    }
  }
  return GENERIC_ERROR;
}

interface AccountRowProps {
  account: Account;
  token: string;
  onChanged: (account: Account) => void;
}

/**
 * One account in the admin's table. Admin accounts have no controls: they are managed directly in
 * the database, and the API would refuse the change (409). Deactivating asks first, because the
 * account is locked out at once (KAN-2397); activating does not.
 */
export function AccountRow({ account, token, onChanged }: AccountRowProps) {
  const [role, setRole] = useState<Role>(account.role);
  const [fieldTechnician, setFieldTechnician] = useState(account.fieldTechnician);
  const [error, setError] = useState<string | null>(null);
  const [confirmingDeactivate, setConfirmingDeactivate] = useState(false);
  const [busy, setBusy] = useState(false);
  const isAdmin = account.role === "ADMIN";
  const canBeTechnician = role === "OPERATOR";

  async function run(change: () => Promise<Account>) {
    setBusy(true);
    setError(null);
    setConfirmingDeactivate(false);
    try {
      onChanged(await change());
    } catch (failure: unknown) {
      setError(messageFor(failure));
    } finally {
      setBusy(false);
    }
  }

  return (
    <tr>
      <th scope="row">{account.name}</th>
      <td>{account.email}</td>
      <td>
        {isAdmin ? (
          ROLE_LABELS.ADMIN
        ) : (
          <select
            aria-label={`Role for ${account.name}`}
            value={role}
            onChange={(event) => setRole(event.target.value as Role)}
          >
            {ASSIGNABLE_ROLES.map((option) => (
              <option key={option} value={option}>
                {ROLE_LABELS[option]}
              </option>
            ))}
          </select>
        )}
      </td>
      <td>
        {isAdmin ? (
          "—"
        ) : (
          <label className="checkbox">
            <input
              type="checkbox"
              checked={canBeTechnician && fieldTechnician}
              disabled={!canBeTechnician}
              onChange={(event) => setFieldTechnician(event.target.checked)}
            />
            Field technician
          </label>
        )}
      </td>
      <td>
        <Chip tone={account.active ? "good" : "idle"}>
          {account.active ? "Active" : "Inactive"}
        </Chip>
      </td>
      <td>
        {!isAdmin && confirmingDeactivate && (
          <div className="row-actions">
            <span>{`Deactivate ${account.name}? They will no longer be able to log in.`}</span>
            <button
              type="button"
              className="button button-small button-danger"
              disabled={busy}
              onClick={() => void run(() => setActive(account.id, false, token))}
            >
              Yes, deactivate
            </button>
            <button
              type="button"
              className="button button-secondary button-small"
              onClick={() => setConfirmingDeactivate(false)}
            >
              Cancel
            </button>
          </div>
        )}
        {!isAdmin && !confirmingDeactivate && (
          <div className="row-actions">
            <button
              type="button"
              className="button button-small"
              disabled={busy}
              onClick={() =>
                void run(() =>
                  changeRole(account.id, role, canBeTechnician && fieldTechnician, token),
                )
              }
            >
              Save
            </button>
            <button
              type="button"
              className="button button-secondary button-small"
              disabled={busy}
              onClick={() => {
                if (account.active) {
                  setConfirmingDeactivate(true);
                } else {
                  void run(() => setActive(account.id, true, token));
                }
              }}
            >
              {account.active ? "Deactivate" : "Activate"}
            </button>
            {error && (
              <p role="alert" className="field-error">
                {error}
              </p>
            )}
          </div>
        )}
      </td>
    </tr>
  );
}
