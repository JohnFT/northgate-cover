import { defineConfig, devices } from '@playwright/test';

// Browser tests of the main user flows against a running stack
// (./preview.sh locally, or the CI regression job).
const desktop = { ...devices['Desktop Chrome'], viewport: { width: 1280, height: 900 } };
const desktopShots = '{testDir}/{testFileName}-snapshots/{arg}-desktop-{platform}{ext}';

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
    locale: 'en-GB',
    timezoneId: 'UTC',
    // Traces record typed values, the password included: keep them off in public CI artifacts.
    trace: process.env.CI ? 'off' : 'retain-on-failure',
    screenshot: 'only-on-failure',
  },
  projects: [
    // The same flows through the main backend, through the simple backend and
    // on a phone. Desktop screenshots are shared by both backends: they must
    // look the same whichever one answers.
    {
      name: 'current',
      snapshotPathTemplate: desktopShots,
      use: { ...desktop, baseURL: process.env.E2E_BASE_URL ?? 'http://127.0.0.1:4201' },
    },
    {
      name: 'simple',
      snapshotPathTemplate: desktopShots,
      // localhost, not 127.0.0.1: the browser keeps its session cookie apart.
      use: { ...desktop, baseURL: process.env.E2E_SIMPLE_BASE_URL ?? 'http://localhost:4202' },
    },
    {
      name: 'mobile',
      snapshotPathTemplate: '{testDir}/{testFileName}-snapshots/{arg}-mobile-{platform}{ext}',
      // Pixel 7 size and touch. isMobile is off: the layout follows the width,
      // and with it on Playwright draws screenshot masks in the wrong place.
      use: { ...devices['Pixel 7'], isMobile: false, baseURL: process.env.E2E_BASE_URL ?? 'http://127.0.0.1:4201' },
    },
  ],
});
