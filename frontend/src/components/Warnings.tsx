import { WARNINGS } from '../format';
import type { WarningCode } from '../types';

export function Warnings({ codes }: { codes: WarningCode[] }) {
  if (codes.length === 0) return null;
  return (
    <ul className="warnings" aria-label="Warnings">
      {codes.map((code) => (
        // An unfamiliar code is still shown rather than hidden.
        <li key={code}>{WARNINGS[code] ?? code}</li>
      ))}
    </ul>
  );
}
