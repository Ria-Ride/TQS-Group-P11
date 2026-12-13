interface BarProps {
  value: number;
  max: number;
  tone?: "plain" | "warn";
  /** A target to compare with, drawn as a line across the bar. */
  target?: number;
}

/** A thin bar next to a number in a table. Hidden from screen readers: the number says it all. */
export function Bar({ value, max, tone = "plain", target }: BarProps) {
  const share = (amount: number) =>
    `${max <= 0 ? 0 : Math.min(100, Math.max(0, (amount / max) * 100))}%`;
  return (
    <span className={`bar bar-${tone}`} aria-hidden="true">
      <span className="bar-fill" style={{ width: share(value) }} />
      {target !== undefined && <span className="bar-target" style={{ left: share(target) }} />}
    </span>
  );
}
