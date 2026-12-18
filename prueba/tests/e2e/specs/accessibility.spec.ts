import { expect, test, type Page } from '@playwright/test';
import { baseUrl, createQuoteInWizard, day, expectAccessible, runId, signIn } from './support';

// WCAG 2.1 A/AA scan (axe-core) of every main screen, in its normal state and
// with forms filled in. Tagged @a11y: CI runs it as its own step. Desktop and
// phone; the simple backend serves the same pages, so it is skipped.
test.describe('accessibility', { tag: '@a11y' }, () => {
  test.describe.configure({ mode: 'serial' });

  let page: Page;
  let policyUrl: string;

  test.beforeAll(async ({ browser }, testInfo) => {
    test.skip(testInfo.project.name === 'simple', 'Same pages as the current project');
    page = await (await browser.newContext()).newPage(); // axe needs a context of its own
  });

  test.afterAll(async () => {
    await page?.context().close();
  });

  /** Opens a page, waits for its title and data, then scans it. */
  async function scan(path: string, screen: string): Promise<void> {
    await page.goto(path);
    await expect(page.locator('main h1').first()).toBeVisible();
    await page.waitForTimeout(1000); // data loaded and hydrated
    await expectAccessible(page, screen);
  }

  test('sign-in page', async () => {
    await page.context().addCookies([{ name: 'ng-locale', value: 'en', url: baseUrl() }]);
    await scan('/login', 'sign-in');
    await signIn(page);
  });

  test('workspace pages', async () => {
    await scan('/', 'dashboard');
    await scan('/quotes', 'quotations');
    await scan('/policies', 'policies');
    await scan('/risk-review', 'risk review');
    await scan('/admin/markets', 'markets');
    await scan('/admin/users/new', 'create user');
    await scan('/change-password', 'change password');
  });

  test('quotation wizard, every step, and the quotation record', async () => {
    const name = `A11y Shop ${runId()}`;
    await createQuoteInWizard(page, { name, type: 'Retail shop', insuredValue: 120000 }, (step) =>
      expectAccessible(page, `wizard: ${step}`),
    );
    await page.getByRole('link', { name: 'View quotation' }).click();
    await expect(page.getByRole('heading', { name })).toBeVisible({ timeout: 30_000 });
    await expectAccessible(page, 'quotation record');

    await page.getByRole('textbox', { name: /^Reason/ }).fill('Accessibility check');
    await page.getByRole('button', { name: 'Issue policy' }).click();
    const row = page.getByRole('row', { name: new RegExp(`${name}.*Active`) });
    await expect(row).toBeVisible({ timeout: 30_000 });
    await row.getByRole('link', { name: /POL-/ }).click();
    await expect(page.getByRole('heading', { name })).toBeVisible();
    policyUrl = page.url();
  });

  test('policy, its tabs, and the endorsement and cancellation forms', async () => {
    await page.goto(policyUrl);
    await expect(page.getByRole('heading', { name: 'Policy overview' })).toBeVisible();
    for (const tab of ['Overview', 'Endorsements', 'Movements', 'History']) {
      await page.getByRole('button', { name: tab, exact: true }).click();
      await expectAccessible(page, `policy: ${tab}`);
    }

    await page.goto(policyUrl);
    await page.getByRole('link', { name: 'Create endorsement' }).click();
    await page.getByRole('textbox', { name: /New insured value/ }).pressSequentially('150000');
    await page.getByRole('textbox', { name: 'Effective date' }).fill(day(30));
    await page.getByRole('combobox', { name: 'Reason' }).selectOption({ label: 'Business expansion' });
    await expect(page.getByRole('heading', { name: 'How it is calculated' })).toBeVisible();
    await expectAccessible(page, 'create endorsement');

    await page.goto(policyUrl);
    await page.getByRole('link', { name: 'Cancel policy' }).click();
    await page.getByRole('textbox', { name: /Effective cancellation date/ }).fill(day(60));
    await page.getByRole('combobox', { name: 'Reason' }).selectOption({ label: 'Client request' });
    await expect(page.getByRole('heading', { name: 'How it is calculated' })).toBeVisible();
    await expectAccessible(page, 'schedule cancellation');
  });
});
