import type { TicketState } from "../api/maintenance";

/** BR20: a ticket can be (re)assigned until the work starts. */
export const ASSIGNABLE_STATES: TicketState[] = ["OPEN", "ASSIGNED"];

/** US11: the longest work done the API accepts. */
export const WORK_DONE_MAX = 1000;
