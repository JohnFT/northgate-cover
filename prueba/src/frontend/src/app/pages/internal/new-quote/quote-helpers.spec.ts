import type { QuoteSimulation } from '@shared/contracts/quote.contract';
import { iso, coverageEnd, premiumChart, rate } from './quote-helpers';

it('uses UTC dates and clamps the anniversary before subtracting one day', () => {
  expect(iso(new Date('2024-02-28T23:00:00-05:00'))).toBe('2024-02-29');
  expect(coverageEnd('2024-02-29', 12)).toBe('2025-02-27');
  expect(coverageEnd('2026-01-01', 6)).toBe('2026-06-30');
});
it('rounds percentage changes to four decimals', () => expect(rate(1.1234567)).toBe(12.3457));
it('sorts chart points without reordering choices and staggers duplicate labels', () => {
  const result = {
    riskLoadingThreshold: 100,
    options: [200, 100, 100].map((insuredValue) => ({ insuredValue, annualPremium: 10 })),
  } as QuoteSimulation;
  const chart = premiumChart(result)!;
  expect(chart.data[0].insuredValue).toBe(100);
  expect(result.options[0].insuredValue).toBe(200);
  expect(chart.offsets).toEqual([18, 18, 40]);
  expect(premiumChart(null)).toBeNull();
});
