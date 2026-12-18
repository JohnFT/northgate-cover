import { type QuoteSimulation } from '@shared/contracts/quote.contract';

export const iso = (d: Date) => d.toISOString().slice(0, 10);
export function coverageEnd(start: string, months: number) {
  const date = new Date(start + 'T00:00:00Z');
  const day = date.getUTCDate();
  date.setUTCMonth(date.getUTCMonth() + months);
  // Clamp a leap-day anniversary to February 28 before subtracting a day.
  if (date.getUTCDate() !== day) date.setUTCDate(0);
  date.setUTCDate(date.getUTCDate() - 1);
  return iso(date);
}
export function premiumChart(result: QuoteSimulation | null) {
  if (!result) return null;
  const data = [...result.options].sort((a, b) => a.insuredValue - b.insuredValue);
  const low = Math.min(data[0].insuredValue, result.riskLoadingThreshold);
  const high = Math.max(data[data.length - 1].insuredValue, result.riskLoadingThreshold, low + 1);
  const top = Math.max(1, ...data.map((o) => o.annualPremium)) * 1.15;
  const x = (n: number) => 60 + (310 * (n - low)) / (high - low);
  const y = (n: number) => 195 - (145 * n) / top;
  const ticks = Array.from({ length: 5 }, (_, i) => ({
    x: low + ((high - low) * i) / 4,
    y: (top * i) / 4,
  }));
  return {
    data,
    x,
    y,
    ticks,
    // Stagger nearby labels, including identical options at the market limits.
    offsets: result.options.slice(0, 3).map((o, i) => {
      const close = result.options
        .slice(0, i)
        .filter((other) => Math.abs(x(other.insuredValue) - x(o.insuredValue)) < 22).length;
      return (y(o.annualPremium) < 105 ? 1 : -1) * (18 + close * 22);
    }),
    line: data.map((o) => x(o.insuredValue) + ',' + y(o.annualPremium)).join(' '),
  };
}
export function rate(factor: number) {
  return Number(((factor - 1) * 100).toFixed(4));
}
