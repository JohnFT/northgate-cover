// Takes the screenshots of docs/images from a running preview, with a sample
// case of its own: node docs-screenshots.mjs (from prueba/tests/e2e).
import { chromium, devices } from '@playwright/test';
import { readFileSync } from 'node:fs';

const base = process.env.E2E_BASE_URL ?? 'http://127.0.0.1:4201';
const out = new URL('../../../docs/images/', import.meta.url).pathname;
const password =
  process.env.E2E_PASSWORD ??
  /^PREVIEW_PASSWORD=(.*)$/m.exec(readFileSync(new URL('../../../secrets/preview/.env', import.meta.url), 'utf8'))[1];
const day = (n) => new Date(Date.now() + n * 86_400_000).toISOString().slice(0, 10);
const suffix = Date.now().toString(36).slice(-3).toUpperCase();

const browser = await chromium.launch();
async function session(options) {
  const context = await browser.newContext({ locale: 'en-GB', timezoneId: 'UTC', ...options });
  await context.addCookies([{ name: 'ng-locale', value: 'en', url: base }]);
  const page = await context.newPage();
  page.setDefaultTimeout(20_000);
  await page.goto(base + '/login');
  await page.getByRole('textbox', { name: 'Username or work email' }).fill('admin');
  await page.getByRole('textbox', { name: 'Password' }).fill(password);
  await page.getByRole('button', { name: /Sign in/ }).click();
  await page.getByRole('heading', { name: /^Welcome, / }).waitFor();
  return page;
}
const shot = (page, name, options = {}) => page.screenshot({ path: out + name, ...options });

const page = await session({ viewport: { width: 1280, height: 860 } });
await shot(page, 'dashboard.png');

// Wizard: a €250,000 restaurant, up to the simulation step.
await page.goto(base + '/quotes/new');
await page.getByRole('heading', { name: 'Business information' }).waitFor();
await page.waitForTimeout(1000);
await page.getByRole('textbox', { name: 'Business name' }).fill(`Blue River Restaurant ${suffix}`);
await page.getByRole('textbox', { name: /Identification number/ }).fill(`ESB${suffix}2024`);
await page.getByRole('radio', { name: /^Restaurant/ }).check();
await page.getByRole('button', { name: 'Continue' }).click();
await page.getByRole('textbox', { name: /Insured value/ }).pressSequentially('250000');
await page.getByRole('textbox', { name: /Coverage start date/ }).fill(day(0));
await page.getByRole('button', { name: 'Continue' }).click();
await page.getByRole('heading', { name: 'Simulation & comparison' }).waitFor();
await page.waitForTimeout(800);
await shot(page, 'quote-simulation.png', { fullPage: true });
await page.getByRole('button', { name: 'Continue to review' }).click();
await page.getByRole('textbox', { name: /Reason \/ note/ }).fill('New customer, walk-in visit');
await page.getByRole('button', { name: 'Create quotation' }).click();
await page.getByRole('heading', { name: 'Quotation created' }).waitFor();
await page.getByRole('link', { name: 'View quotation' }).click();
await page.getByRole('heading', { name: `Blue River Restaurant ${suffix}` }).waitFor({ timeout: 30_000 });
await page.getByRole('heading', { name: 'Issue policy' }).waitFor();
await page.getByRole('textbox', { name: /^Reason/ }).fill('Customer accepted the quote');
await page.getByRole('button', { name: 'Issue policy' }).click();
const row = page.getByRole('row', { name: new RegExp(`Blue River Restaurant ${suffix}.*Active`) });
await row.waitFor({ timeout: 30_000 });
await row.getByRole('link', { name: /POL-/ }).click();
await page.getByRole('heading', { name: `Blue River Restaurant ${suffix}` }).waitFor();
const policyUrl = page.url();

// Endorsement: €300,000 from day 30, with the backend's calculation.
await page.getByRole('link', { name: 'Create endorsement' }).click();
await page.getByRole('textbox', { name: /New insured value/ }).pressSequentially('300000');
await page.getByRole('textbox', { name: 'Effective date' }).fill(day(30));
await page.getByRole('combobox', { name: 'Reason' }).selectOption({ label: 'Business expansion' });
await page.getByRole('heading', { name: 'How it is calculated' }).waitFor();
await page.waitForTimeout(800);
await shot(page, 'endorsement.png', { fullPage: true });
await page.getByRole('button', { name: 'Confirm endorsement' }).click();
await page.getByRole('heading', { name: 'Endorsement created' }).waitFor();

// The policy with its versions and movements, once the read model has caught up.
for (let i = 0; i < 15; i++) {
  await page.goto(policyUrl);
  await page.getByRole('button', { name: 'Movements' }).click();
  if (await page.getByRole('row', { name: /Endorsement/ }).count()) break;
  await page.waitForTimeout(2000);
}
await page.waitForTimeout(800);
await shot(page, 'policy.png', { fullPage: true });

await page.goto(base + '/risk-review');
await page.waitForTimeout(2500);
await shot(page, 'risk-review.png');

// The wizard on a phone.
const phone = await session({ ...devices['Pixel 7'], isMobile: false, deviceScaleFactor: 2 });
await phone.goto(base + '/quotes/new');
await phone.getByRole('heading', { name: 'Business information' }).waitFor();
await phone.waitForTimeout(1000);
await shot(phone, 'mobile-wizard.png');

await browser.close();
process.exit(0);
