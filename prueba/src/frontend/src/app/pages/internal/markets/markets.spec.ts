import { installDialogStub } from '../../../shared/ui/modal/modal.testing';
import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';

import type {
  MarketPeriod,
  MarketsOverview,
  MarketVersion,
} from '@shared/contracts/market.contract';
import { provideTestContent, settle } from '../../../core/content/content.testing';
import { groupByCurrency, Markets } from './markets';

installDialogStub();
const rates = { OFFICE: 1.2, RETAIL_SHOP: 2.1, RESTAURANT: 3.4, WORKSHOP: 4.5 };
const version = (marketId: string, v: number, currency: string): MarketVersion => ({
  marketId,
  version: v,
  currency,
  minimumInsuredValue: 10000,
  maximumInsuredValue: 2000000,
  minimumPremium: 150 + v,
  riskLoadingThreshold: 500000,
  riskLoadingFactor: 1.1,
  manualReviewThreshold: 500000,
  rates,
  createdAt: '2026-12-01T00:00:00Z',
  createdBy: v === 1 ? null : '7b0c0d2e-0000-4000-8000-000000000001',
});
const period = (
  id: string,
  marketId: string,
  v: number,
  currency: string,
  status: MarketPeriod['status'],
  validFrom: string,
): MarketPeriod => ({
  activationId: id,
  marketId,
  version: v,
  currency,
  validFrom,
  validTo: null,
  status,
  createdAt: '2026-12-01T00:00:00Z',
  createdBy: null,
  endedAt: null,
  endedBy: null,
});
const OVERVIEW: MarketsOverview = {
  now: '2026-12-18T10:00:00Z',
  versions: [
    version('EXERCISE_EUR', 1, 'EUR'),
    version('EXERCISE_EUR', 2, 'EUR'),
    version('EXERCISE_GBP', 1, 'GBP'),
  ],
  periods: [
    period(
      '00000000-0000-4000-8000-000000000001',
      'EXERCISE_EUR',
      1,
      'EUR',
      'ACTIVE',
      '2000-01-01T00:00:00Z',
    ),
    period(
      '00000000-0000-4000-8000-000000000002',
      'EXERCISE_EUR',
      2,
      'EUR',
      'SCHEDULED',
      '2027-01-01T00:00:00Z',
    ),
  ],
};

async function render() {
  TestBed.configureTestingModule({
    providers: [
      provideRouter([]),
      provideHttpClient(),
      provideHttpClientTesting(),
      provideTestContent(),
    ],
  });
  const fixture = TestBed.createComponent(Markets);
  const http = TestBed.inject(HttpTestingController);
  await settle(fixture);
  http.expectOne('/api/markets').flush(OVERVIEW);
  await settle(fixture);
  const root: HTMLElement = fixture.nativeElement;
  const section = (currency: string) =>
    root.querySelector<HTMLElement>(`[data-currency=${currency}]`)!;
  const button = (scope: HTMLElement, label: string) =>
    [...scope.querySelectorAll<HTMLButtonElement>('button')].find(
      (b) => b.textContent!.trim() === label,
    )!;
  const type = (name: string, value: string) => {
    const input = root.querySelector<HTMLInputElement>(`input[name=${name}]`)!;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  };
  const submit = async () => {
    root.querySelector<HTMLFormElement>('form')!.dispatchEvent(new Event('submit'));
    await settle(fixture);
  };
  return { fixture, http, root, section, button, type, submit, wait: () => settle(fixture) };
}

it('groups versions and periods by currency', () => {
  const [eur, gbp] = groupByCurrency(OVERVIEW);
  expect(eur.currency).toBe('EUR');
  expect(eur.versions.map((v) => v.version)).toEqual([2, 1]);
  expect(eur.activeVersion?.version).toBe(1);
  expect(eur.scheduled.map((p) => p.version)).toEqual([2]);
  expect(gbp.active).toBeNull();
});

it('shows the version in force per currency, and currencies without one', async () => {
  const { section } = await render();
  expect(section('EUR').textContent).toContain('In force: EXERCISE_EUR v1');
  expect(section('EUR').textContent).toContain('Scheduled: v2');
  expect(section('GBP').textContent).toContain('No version in force');
});

it('creates the next version from a copy of an existing one', async () => {
  const { http, root, section, button, type, submit, wait } = await render();
  button(section('EUR'), 'New version from this one').click();
  await wait();
  expect(root.querySelector<HTMLInputElement>('input[name=minimumPremium]')!.value).toBe('152');
  type('minimumPremium', '175,5');
  await submit();

  const request = http.expectOne('/api/markets/versions');
  expect(request.request.body).toMatchObject({
    marketId: 'EXERCISE_EUR',
    currency: 'EUR',
    minimumPremium: 175.5,
    rates,
  });
  request.flush(version('EXERCISE_EUR', 3, 'EUR'));
  await wait();
  http.expectOne('/api/markets').flush(OVERVIEW);
  await wait();
  expect(root.querySelector('[role=status]')?.textContent).toContain('EXERCISE_EUR v3 created');
});

it('enables a version replacing the one in force and explains an overlap', async () => {
  const { http, root, section, button, type, submit, wait } = await render();
  button(section('GBP'), 'Enable').click();
  await wait();
  type('validFrom', '2027-02-01T09:30');
  await submit();

  const request = http.expectOne('/api/markets/periods');
  expect(request.request.body).toEqual({
    marketId: 'EXERCISE_GBP',
    version: 1,
    validFrom: '2027-02-01T09:30:00.000Z',
    replace: true,
  });
  request.flush(
    { code: 'MARKET_ACTIVATION_OVERLAP', detail: 'overlap' },
    { status: 409, statusText: 'Conflict' },
  );
  await wait();
  expect(root.querySelector('[role=alert]')?.textContent).toContain(
    'Another version of this currency',
  );
});

it('rejects an incomplete or invalid version before calling the BFF', async () => {
  const { http, root, button, type, submit, wait } = await render();
  button(root, 'New market').click();
  await wait();
  await submit();
  expect(root.querySelector('[role=alert]')?.textContent).toContain('Fill in the required fields');
  type('marketId', 'exercise_gbp');
  type('currency', 'gbp');
  for (const name of [
    'minimumInsuredValue',
    'maximumInsuredValue',
    'minimumPremium',
    'riskLoadingThreshold',
    'manualReviewThreshold',
  ]) {
    type(name, '100');
  }
  for (const name of ['rate-OFFICE', 'rate-RETAIL_SHOP', 'rate-RESTAURANT', 'rate-WORKSHOP'])
    type(name, '1');
  type('minimumPremium', 'abc');
  await submit();
  expect(root.querySelector('[role=alert]')?.textContent).toContain('minimumPremium');
  http.expectNone('/api/markets/versions');
});

it('keeps period actions local to the selected currency and opens the end dialog', async () => {
  const { section, wait, root, button } = await render();
  const eur = section('EUR');
  expect(eur.querySelector('h2')?.textContent).toBe('Euro');
  expect(eur.querySelectorAll('app-value-tiles strong')).toHaveLength(4);
  button(eur, 'Validity periods').click();
  await wait();
  expect(section('GBP').querySelector('[role=tab][aria-selected=true]')?.textContent?.trim()).toBe(
    'Versions',
  );
  eur.querySelector<HTMLButtonElement>('[data-status=ACTIVE] button')!.click();
  await wait();
  expect(root.querySelector('dialog[open] input[name=endAt]')).toBeTruthy();
});
