import { expect, test, type Page } from '@playwright/test';
import { baseUrl, createQuoteInWizard, day, euros, prorated, runId, signIn, volatile } from './support';

// The main user flows of the exercise, in the browser, in order:
// sign-in → quote → issue → endorse → withdraw endorsement → cancel →
// withdraw cancellation → movements, plus the risk review of a large quote.
test.describe.configure({ mode: 'serial' });

let page: Page;
let policyUrl: string;
const endorsementImpact = prorated(170, 0, 30); // (510 − 340) × remaining / term days

test.beforeAll(async ({ browser }) => {
  page = await (await browser.newContext()).newPage(); // a context of its own: axe needs it
});

test.afterAll(async () => {
  await page.context().close();
});

test('sign-in page', async () => {
  await page.context().addCookies([{ name: 'ng-locale', value: 'en', url: baseUrl() }]);
  await page.goto('/login');
  await expect(page.getByRole('heading', { name: 'Welcome back' })).toBeVisible();
  await expect.soft(page).toHaveScreenshot('login.png', { fullPage: true });

  await page.getByRole('textbox', { name: 'Username or work email' }).fill('admin');
  await page.getByRole('textbox', { name: 'Password' }).fill('wrong-password-123');
  await page.getByRole('button', { name: /Sign in/ }).click();
  await expect(page.getByRole('alert')).toHaveText(/Incorrect username or password/);

  await signIn(page);
});

test('R01 + R03: quote a restaurant and issue the policy', async () => {
  await createQuoteInWizard(page, { name: `E2E Café ${runId()}`, type: 'Restaurant', insuredValue: 100000 }, async (step) => {
    if (step === 'coverage') {
      // Regression: nothing may cover the empty date's "dd/mm/yyyy" text.
      const startField = page.locator('label').filter({ has: page.getByRole('textbox', { name: /Coverage start date/ }) });
      await expect.soft(startField).toHaveScreenshot('start-date-field.png', { timeout: 10_000 });
    }
    if (step === 'review') {
      const review = page.getByRole('group').filter({ has: page.getByRole('heading', { name: 'Review your quotation' }) });
      await expect.soft(review).toHaveScreenshot('quote-review.png', { mask: volatile(page), timeout: 10_000 });
    }
  });
  await expect(page.getByText('€340.00').first()).toBeVisible(); // R01.1: 100,000 × 3.40‰
  await page.getByRole('link', { name: 'View quotation' }).click();
  await expect(page).toHaveURL(/\/quotes\/[0-9a-f-]{36}$/);
  await expect(page.getByRole('heading', { name: `E2E Café ${runId()}` })).toBeVisible({ timeout: 30_000 });
  await expect(page.getByText('Ready to issue').first()).toBeVisible();
  await page.getByRole('textbox', { name: /^Reason/ }).fill('Customer accepted the quote');
  await page.getByRole('button', { name: 'Issue policy' }).click();

  const row = page.getByRole('row', { name: new RegExp(`E2E Café ${runId()}.*Active`) });
  await expect(row).toBeVisible({ timeout: 30_000 }); // read model is eventually consistent
  await row.getByRole('link', { name: /POL-/ }).click();
  await expect(page.getByRole('heading', { name: `E2E Café ${runId()}` })).toBeVisible();
  policyUrl = page.url();
  // Tab labels stay whole on a phone (the bar scrolls instead of breaking words).
  const tabs = page.locator('div').filter({ has: page.getByRole('button', { name: 'Movements' }) }).filter({ has: page.getByRole('button', { name: 'History' }) }).last();
  await expect.soft(tabs).toHaveScreenshot('policy-tabs.png', { timeout: 10_000 });
  await expect(page.getByRole('row', { name: /Issue €340\.00 1/ })).toBeVisible();
});

test('R04: endorse the insured value, with the backend simulation', async () => {
  await page.goto(policyUrl);
  await page.getByRole('link', { name: 'Create endorsement' }).click();
  await expect(page.getByRole('heading', { name: 'Create endorsement' })).toBeVisible();
  await page.getByRole('textbox', { name: /New insured value/ }).pressSequentially('150000');
  await page.getByRole('textbox', { name: 'Effective date' }).fill(day(30));
  await page.getByRole('combobox', { name: 'Reason' }).selectOption({ label: 'Business expansion' });

  // Every amount comes from POST /policies/{id}/endorsements/simulation.
  await expect(page.getByText('€150,000.00 × 3.40 ‰ = €510.00')).toBeVisible();
  await expect(page.getByText(`+${euros(endorsementImpact)}`)).toBeVisible();
  const calculation = page.locator('section, div').filter({ has: page.getByRole('heading', { name: 'How it is calculated' }) }).last();
  await expect.soft(calculation).toHaveScreenshot('endorsement-calculation.png', { mask: volatile(page), timeout: 10_000 });

  await page.getByRole('button', { name: 'Confirm endorsement' }).click();
  await expect(page.getByRole('heading', { name: 'Endorsement created' })).toBeVisible();
  await expect(page.getByText(`+${euros(endorsementImpact)}`)).toBeVisible(); // same amount as the simulation
});

test('R04: only one pending endorsement, and it can be withdrawn', async () => {
  // Wait until the read model shows version 2 as scheduled.
  await page.goto(policyUrl);
  const versions = page.getByRole('complementary').filter({ has: page.getByRole('heading', { name: 'Versions' }) });
  const scheduled = versions.locator('div').filter({ hasText: /^Version 2/ }).filter({ hasText: 'Scheduled' }).last();
  await expect(async () => {
    await page.reload();
    await expect(scheduled).toBeVisible({ timeout: 3_000 });
  }).toPass({ timeout: 45_000 });

  await page.getByRole('link', { name: 'Create endorsement' }).click();
  await expect(page.getByTestId('pending-endorsement')).toHaveText(/An endorsement is already scheduled for .* \(version 2\)/);

  await page.goBack();
  const withdraw = scheduled.getByRole('link', { name: 'Withdraw endorsement' });
  // Regression: it must look like a button, not a plain text link.
  await expect(withdraw).toHaveClass(/\bbtn\b/);
  expect(await withdraw.evaluate((el) => parseFloat(getComputedStyle(el).borderTopWidth))).toBeGreaterThan(0);
  await expect.soft(scheduled).toHaveScreenshot('scheduled-endorsement-card.png', { mask: volatile(page), timeout: 10_000 });

  await withdraw.click();
  await expect(page.getByRole('heading', { name: 'Withdraw endorsement', level: 1 })).toBeVisible();
  await page.getByRole('combobox', { name: 'Reason' }).selectOption({ label: 'Client request' });
  await page.getByRole('checkbox', { name: 'I confirm withdrawal of the scheduled endorsement.' }).check();
  await page.getByRole('button', { name: 'Withdraw endorsement' }).click();
  await expect(page.getByRole('status')).toContainText(
    `Version 2 is withdrawn. Compensating movement recorded: -${euros(endorsementImpact)}.`,
  );
});

test('R05: schedule a cancellation with a prorated refund', async () => {
  await page.goto(policyUrl);
  await page.getByRole('link', { name: 'Cancel policy' }).click();
  await expect(page.getByRole('heading', { name: 'Schedule cancellation' })).toBeVisible();
  await page.getByRole('textbox', { name: /Effective cancellation date/ }).fill(day(60));
  await page.getByRole('combobox', { name: 'Reason' }).selectOption({ label: 'Client request' });

  const refund = prorated(340, 0, 60); // back to €340 after the withdrawn endorsement
  await expect(page.getByText(new RegExp(`Annual premium €340\\.00 × \\d+ / \\d+ = ${euros(refund)}`))).toBeVisible();
  const estimate = page.locator('section, div').filter({ has: page.getByRole('heading', { name: 'Estimated refund', level: 2 }) }).last();
  await expect.soft(estimate).toHaveScreenshot('cancellation-estimate.png', { mask: volatile(page), timeout: 10_000 });

  await page.getByRole('button', { name: 'Schedule cancellation' }).click();
  await expect(page.getByRole('status')).toContainText(`Refund · ${euros(refund)}`);
});

test('R05: withdraw the scheduled cancellation', async () => {
  await page.getByRole('status').getByRole('link', { name: 'Withdraw cancellation' }).click();
  await expect(page.getByRole('heading', { name: 'Withdraw cancellation', level: 1 })).toBeVisible();
  await expect(page.getByText('CANCELLATION_SCHEDULED → ACTIVE')).toBeVisible();
  await page.getByRole('combobox', { name: 'Reason' }).selectOption({ index: 1 });
  await page.getByRole('checkbox', { name: 'I confirm withdrawal of the scheduled cancellation.' }).check();
  await page.getByRole('button', { name: 'Withdraw cancellation' }).click();
  await expect(page.getByRole('status')).toContainText('Coverage remains active');
});

test('R06: the ledger only grows, with compensating movements', async () => {
  await page.goto(policyUrl);
  await page.getByRole('button', { name: 'Movements' }).click();
  const table = page.getByRole('table').filter({ has: page.getByRole('columnheader', { name: 'Type' }) });
  await expect(async () => {
    await page.reload();
    await page.getByRole('button', { name: 'Movements' }).click();
    await expect(table.getByRole('row')).toHaveCount(6, { timeout: 3_000 }); // header + 5 movements
  }).toPass({ timeout: 45_000 });

  const e = euros(endorsementImpact);
  const r = euros(prorated(340, 0, 60));
  const rows = table.getByRole('row');
  await expect(rows.nth(1)).toContainText(`Issue €340.00 1`);
  await expect(rows.nth(2)).toContainText(`Endorsement ${e} 2`);
  await expect(rows.nth(3)).toContainText(`Endorsement reversal -${e} 2`);
  await expect(rows.nth(4)).toContainText(`Cancellation refund -${r}`);
  await expect(rows.nth(5)).toContainText(`Refund reversal ${r}`);
  await expect(page.getByRole('heading', { name: `E2E Café ${runId()}` })).toBeVisible();
  await expect(page.getByText('Active', { exact: true }).first()).toBeVisible();
});

test('R02: a quote over €500,000 waits for risk review, then can be issued', async () => {
  const name = `E2E Taller ${runId()}`;
  await createQuoteInWizard(page, { name, type: 'Workshop', insuredValue: 600000 });
  await expect(page.getByText('Pending review').first()).toBeVisible();

  await page.goto('/risk-review');
  const row = page.getByRole('row', { name: new RegExp(name) });
  await expect(async () => {
    await page.reload();
    await expect(row).toBeVisible({ timeout: 3_000 });
  }).toPass({ timeout: 45_000 });
  await row.getByRole('link').first().click();
  await expect(page.getByRole('heading', { name })).toBeVisible();
  await expect(page.getByText('€2,970.00')).toBeVisible(); // 600,000 × 4.95 ‰
  await expect(page.getByText('Manual review required')).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Issue policy' })).toHaveCount(0);

  await page.getByRole('textbox', { name: /^Reason/ }).fill('Site inspection passed');
  await page.getByRole('button', { name: 'Approve' }).click();
  await expect(page.getByRole('heading', { name: 'Issue policy' })).toBeVisible({ timeout: 30_000 });
  await expect(page.getByText('Site inspection passed')).toBeVisible();

  await page.getByRole('textbox', { name: /^Reason/ }).fill('Approved by risk, customer accepted');
  await page.getByRole('button', { name: 'Issue policy' }).click();
  await expect(page.getByRole('row', { name: new RegExp(`${name}.*€2,970\\.00.*Active`) })).toBeVisible({ timeout: 30_000 });
});
