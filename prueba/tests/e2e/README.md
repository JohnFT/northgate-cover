# Browser tests of the main flows (Playwright)

These tests drive Chromium through the running application, the way a user
does, and check the amounts the business rules give. They create their own
quotations and policies (names end in a random suffix), so they can run again
and again against the same database.

| Test | Requirement | What it checks |
| --- | --- | --- |
| sign-in page | Access | Wrong password message, then sign-in as `admin`; screenshot of the page |
| quote a restaurant and issue the policy | R01, R03 | Five-step wizard, €100,000 × 3.40 ‰ = €340.00, issue from the quotation; screenshot of the review step |
| endorse the insured value | R04 | Backend simulation (€510.00, prorated difference) and the same amount after confirming; screenshot of the calculation |
| only one pending endorsement, and it can be withdrawn | R04 | A second endorsement is blocked; **Withdraw endorsement** is styled as a button; withdrawal records the opposite amount; screenshot of the version card |
| schedule a cancellation | R05 | Prorated refund estimate equals the confirmed refund; screenshot of the estimate |
| withdraw the scheduled cancellation | R05 | Status back to active |
| the ledger only grows | R06 | Issue, endorsement, endorsement reversal, cancellation refund and refund reversal, in order and with their signs |
| a quote over €500,000 waits for risk review | R02 | Pending review, no issue form, approve with a reason, then issue |

Dates, ids and day counts change every run; they are masked in screenshots.

## Three projects

Every test runs three times:

| Project | Where | Why |
| --- | --- | --- |
| `current` | http://127.0.0.1:4201, the main backend | The reference run |
| `simple` | http://localhost:4202, the same frontend on the simple backend | Both backends must behave the same; it shares the desktop screenshots with `current`, so they must also look the same |
| `mobile` | :4201 at Pixel 7 size (412 × 839, touch) | The flows work on a phone; its own screenshots (tab bar, stepper, cards) |

`mobile` keeps `isMobile` off: the layout follows the width, and with it on
Playwright draws screenshot masks in the wrong place.

## Accessibility

[`accessibility.spec.ts`](specs/accessibility.spec.ts), tagged `@a11y`, runs
[axe-core](https://github.com/dequelabs/axe-core) with the WCAG 2.0/2.1 A and
AA rules on every main screen, on desktop and phone (the simple backend serves
the same pages, so that project skips it):

- sign-in, dashboard, quotations, policies, risk review, markets, create user,
  change password;
- each of the five wizard steps and the quotation record;
- the policy with each tab (overview, endorsements, movements, history);
- the endorsement and cancellation forms, filled in, with their calculation.

A serious or critical violation fails the test and names the rule and the
elements. CI runs it as its own step, *Accessibility (axe-core, WCAG 2.1 AA)*,
after the flows.

```sh
prueba/tests/e2e/run-in-docker.sh --grep @a11y          # accessibility only
prueba/tests/e2e/run-in-docker.sh --grep-invert @a11y   # flows only
```

## Screenshots for the documentation

`node docs-screenshots.mjs` (with the preview running) creates a sample case
and rewrites the pictures in [docs/images](../../../docs/images/) that the
README tour uses.

## Run

The stack must be running (`./preview.sh` from the repository root: :4201 and
:4202). The admin password is read from `secrets/preview/.env`, or from
`E2E_PASSWORD`; `E2E_BASE_URL` and `E2E_SIMPLE_BASE_URL` point the tests
elsewhere.

```sh
prueba/tests/e2e/run-in-docker.sh                       # as CI does, with screenshots
prueba/tests/e2e/run-in-docker.sh --project simple      # one project only
prueba/tests/e2e/run-in-docker.sh --update-snapshots    # accept intended visual changes
```

`run-in-docker.sh` uses the official `mcr.microsoft.com/playwright` image, so
the screenshots render with the same fonts on a Mac and in CI (an ARM runner,
like Apple silicon). Run directly on macOS, the flows are checked but the
screenshots are skipped:

```sh
cd prueba/tests/e2e && npm ci && npx playwright install chromium && npx playwright test
```

When a test fails, `test-results/` has the screenshot (and locally a trace:
`npx playwright show-trace <file>`). In CI the report is uploaded as the
`playwright-report` artifact; traces are off there because they record typed
values.
