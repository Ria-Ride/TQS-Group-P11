interface TableScrollProps {
  /** What the table holds, as screen readers announce the region; usually the table's own name. */
  label: string;
  children: React.ReactNode;
}

/**
 * The box a wide table scrolls in on a phone, so the page itself never scrolls sideways. It takes
 * the focus, so keyboard users can scroll it with the arrow keys (WCAG 2.1.1), and it is a named
 * region, so screen readers say which table it holds. The focus ring is the global one.
 */
export function TableScroll({ label, children }: TableScrollProps) {
  return (
    <div className="table-scroll" role="region" aria-label={label} tabIndex={0}>
      {children}
    </div>
  );
}