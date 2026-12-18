import type { Page } from '@shared/contracts/common.contract';
import type { DashboardData } from '@shared/contracts/dashboard';
import type { QuoteView } from '@shared/contracts/quote.contract';
import type { PolicyDetails, PolicySummary } from '@shared/contracts/policy.contract';
import type { CurrentUser } from '@shared/contracts/session.contract';

/** Only browser-safe values can be transferred across hydration. */
export interface SsrRequestContext {
  readonly user: CurrentUser | null;
  readonly dashboard?: DashboardData;
  readonly quotes?: Page<QuoteView> | null;
  readonly policies?: Page<PolicySummary> | null;
  readonly quote?: QuoteView | null;
  readonly policy?: PolicyDetails | null;
}
