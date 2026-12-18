import type { EndorseSimulation } from '@shared/contracts/policy.contract';

// The ledger has no proration period. Keep only the two server counts for this tab.
function key(id: string, version: number) {
  return 'endorsement-period:' + id + ':' + version;
}
export function rememberPeriod(id: string, version: number, simulation: EndorseSimulation) {
  const { remainingDays, termDays } = simulation;
  try {
    sessionStorage.setItem(key(id, version), JSON.stringify({ remainingDays, termDays }));
  } catch {
    /* Storage may be disabled. The date is still available. */
  }
}
export function readPeriod(id: string, version: number) {
  try {
    const saved = JSON.parse(sessionStorage.getItem(key(id, version)) ?? 'null');
    if (Number.isInteger(saved?.remainingDays) && Number.isInteger(saved?.termDays))
      return saved as Pick<EndorseSimulation, 'remainingDays' | 'termDays'>;
  } catch {
    /* No usable simulation for this version. */
  }
  return null;
}
