/** A playing card with a target on it: the secret objective. */
export function ObjectiveCardIcon({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 20 28" className={className} aria-hidden="true">
      <rect x="1" y="1" width="18" height="26" rx="3" fill="#f9fafb" stroke="#0e0d08" />
      <circle cx="10" cy="14" r="6.5" fill="#dc2626" />
      <circle cx="10" cy="14" r="4.2" fill="#f9fafb" />
      <circle cx="10" cy="14" r="2" fill="#dc2626" />
    </svg>
  );
}
