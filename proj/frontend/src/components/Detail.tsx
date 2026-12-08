import type { ReactNode } from "react";

interface DetailProps {
  term: string;
  className?: string;
  /** Takes the room of two, for a value such as a period. */
  wide?: boolean;
  children: ReactNode;
}

/** One term and its value inside a <dl className="details">. */
export function Detail({ term, className, wide = false, children }: DetailProps) {
  return (
    <div className={wide ? "detail-wide" : undefined}>
      <dt>{term}</dt>
      <dd className={className}>{children}</dd>
    </div>
  );
}
