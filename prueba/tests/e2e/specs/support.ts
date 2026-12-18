import { readFileSync } from 'node:fs';
import AxeBuilder from '@axe-core/playwright';
import { expect, test, type Locator, type Page } from '@playwright/test';

/** Admin password: E2E_PASSWORD, or the one ./preview.sh generated. */
export function adminPassword(): string {
  if (process.env.E2E_PASSWORD) return process.env.E2E_PASSWORD;
  const env = readFileSync(new URL('../../../../secrets/preview/.env', import.meta.url), 'utf8');
  const match = /^PREVIEW_PASSWORD=(.*)$/m.exec(env);
  if (!match) throw new Error('PREVIEW_PASSWORD not found in secrets/preview/.env');
  return match[1];
}

/** yyyy-mm-dd, n days from today (UTC, like the backend clock). */
export function day(offset = 0): string {
  return new Date(Date.now() + offset * 86_400_000).toISOString().slice(0, 10);
}

/** Expected prorated amount: annualDifference × remaining days / term days, HALF_UP to cents. */
export function prorated(annualDifference: number, startOffset: number, effectiveOffset: number): number {
  const start = new Date(day(startOffset) + 'T00:00:00Z');
  const end = new Date(start);
  end.setUTCFullYear(end.getUTCFullYear() + 1); // term end is start + 1 year - 1 day, inclusive
  const termDays = Math.round((end.getTime() - start.getTime()) / 86_400_000);
  const remaining = termDays - (effectiveOffset - startOffset);
  return Math.round(((annualDifference * remaining) / termDays) * 100 + Number.EPSILON) / 100;
}

/** € amount as the UI shows it in English: €1,234.56 */
export function euros(amount: number): string {
  return '€' + amount.toLocaleString('en-GB', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

/** Unique suffix so every run creates its own records. */
const runStamp = Date.now().toString(36).slice(-5).toUpperCase();

/** Unique per run and per project (C current, S simple, M mobile): names never clash. */
export function runId(): string {
  return runStamp + test.info().project.name[0].toUpperCase();
}

export async function signIn(page: Page): Promise<void> {
  await page.context().addCookies([{ name: 'ng-locale', value: 'en', url: baseUrl() }]);
  await page.goto('/login');
  await page.getByRole('textbox', { name: 'Username or work email' }).fill('admin');
  await page.getByRole('textbox', { name: 'Password' }).fill(adminPassword());
  await page.getByRole('button', { name: /Sign in/ }).click();
  await expect(page).not.toHaveURL(/\/login/);
  await expect(page.getByRole('heading', { name: /^Welcome, / })).toBeVisible();
}

export function baseUrl(): string {
  return test.info().project.use.baseURL ?? 'http://127.0.0.1:4201';
}

/** Parts of the screen that change on every run (dates, ids, numbers), hidden in screenshots. */
export function volatile(page: Page): Locator[] {
  return [
    page.getByText(/\b\d{1,2} [A-Z][a-z]{2} \d{4}\b/),
    page.getByText(/POL-\d{4}-\d+/),
    page.getByText(/MOV-[0-9a-f]{8}/i),
    page.getByText(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}/),
    page.getByText(/\b\d{2}:\d{2}\b/),
    page.getByText(new RegExp(runId())),
    page.getByText(/\b\d+ days\b/),
    page.getByText(/× \d+ \/ \d+/),
  ];
}

/** The five steps of the quotation wizard, for createQuoteInWizard's onStep. */
export type WizardStep = 'business' | 'coverage' | 'simulation' | 'review' | 'result';

/**
 * Creates a quotation through the five-step wizard. onStep runs as each step
 * appears (before it is filled), for screenshots or checks.
 */
export async function createQuoteInWizard(
  page: Page,
  quote: { name: string; type: 'Office' | 'Retail shop' | 'Restaurant' | 'Workshop'; insuredValue: number },
  onStep: (step: WizardStep) => Promise<void> = async () => {},
): Promise<void> {
  await page.goto('/quotes/new');
  await expect(page.getByRole('heading', { name: 'Business information' })).toBeVisible();
  await page.waitForTimeout(1000); // let the server-rendered page hydrate
  await onStep('business');
  await page.getByRole('textbox', { name: 'Business name' }).fill(quote.name);
  await page.getByRole('textbox', { name: /Identification number/ }).fill(`E2E${runId()}`);
  await page.getByRole('radio', { name: new RegExp(`^${quote.type}`) }).check();
  await page.getByRole('button', { name: 'Continue' }).click();

  await expect(page.getByRole('heading', { name: 'Coverage information' })).toBeVisible();
  await onStep('coverage');
  await page.getByRole('textbox', { name: /Insured value/ }).pressSequentially(String(quote.insuredValue));
  await page.getByRole('textbox', { name: /Coverage start date/ }).fill(day(0));
  await page.getByRole('button', { name: 'Continue' }).click();

  await expect(page.getByRole('heading', { name: 'Simulation & comparison' })).toBeVisible();
  await onStep('simulation');
  await page.getByRole('button', { name: 'Continue to review' }).click();

  await expect(page.getByRole('heading', { name: 'Review your quotation' })).toBeVisible();
  await page.getByRole('textbox', { name: /Reason \/ note/ }).fill('E2E test quotation');
  await onStep('review');
  await page.getByRole('button', { name: 'Create quotation' }).click();

  await expect(page.getByText('The quotation has been successfully created.')).toBeVisible();
  await onStep('result');
}

/**
 * WCAG 2.1 A/AA check of the current page with axe-core. Fails on serious and
 * critical violations; names each rule and how many elements break it.
 */
export async function expectAccessible(page: Page, screen: string): Promise<void> {
  const { violations } = await new AxeBuilder({ page })
    .withTags(['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa'])
    .analyze();
  const blocking = violations
    .filter((v) => v.impact === 'serious' || v.impact === 'critical')
    .map((v) => `${v.id} (${v.impact}, ${v.nodes.length}): ${v.help} → ${v.nodes.slice(0, 3).map((n) => n.target.join(' ')).join(' | ')}`);
  expect.soft(blocking, `accessibility of ${screen}`).toEqual([]);
}
