import { defineConfig, devices } from '@playwright/test';

// Browser tests of the main user flows against a running stack
// (./preview.sh locally, or the CI regression job).
export default defineConfig({
  testDir: './specs',
  // Baselines are made in the Linux Playwright image (run-in-docker.sh); fonts
  // differ on macOS, so a run there checks the flows but not the screenshots.
  ignoreSnapshots: process.platform !== 'linux',
  fullyParallel: false,
  workers: 1,
  retries: process.env.CI ? 1 : 0,
  timeout: 90_000,
  expect: {
    timeout: 15_000,
    toHaveScreenshot: { maxDiffPixelRatio: 0.01, animations: 'disabled', caret: 'hide' },
  },
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : [['list']],
  use: {
    baseURL: process.env.E2E_BASE_URL ?? 'http://127.0.0.1:4201',
    locale: 'en-GB',
    timezoneId: 'UTC',
    viewport: { width: 1280, height: 900 },
    // Traces record typed values, the password included: keep them off in public CI artifacts.
    trace: process.env.CI ? 'off' : 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 900 } } }],
});
