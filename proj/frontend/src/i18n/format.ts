/** A date and time as the tourist's language writes it, e.g. "5 Dez. 2026, 14:30" in German. */
export function formatWhen(instant: string, language: string): string {
  return new Intl.DateTimeFormat(language, { dateStyle: "medium", timeStyle: "short" }).format(
    new Date(instant),
  );
}
