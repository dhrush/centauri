/** Shows who an address belongs to, saying so when it cannot be matched or is missing. */
export function Person({ name, address }: { name: string | null; address: string | null }) {
  if (!address) return <span className="missing">Not recorded</span>;
  return (
    <span>
      {name ?? <span className="missing">No matching name</span>} <span className="address">{address}</span>
    </span>
  );
}
