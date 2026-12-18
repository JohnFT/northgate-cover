import type { Page } from './common.contract';
import type { PolicySearchQuery, PolicySummary } from './policy.contract';
import type { QuoteSearchQuery, QuoteView } from './quote.contract';

// The server render and subsequent browser refreshes must ask for identical slices.
export const quoteQueries = {
  open: { status: 'OPEN', size: 1 },
  issued: { status: 'ISSUED', size: 1 },
  pending: { status: 'OPEN', reviewStatus: 'PENDING', size: 3 },
  ready: { readyToIssue: true, size: 3 },
  rejected: { reviewStatus: 'REJECTED', size: 3 },
  expired: { status: 'EXPIRED', size: 3 },
  recentQuotes: { size: 5 },
} satisfies Record<string, QuoteSearchQuery>;
export const policyQueries = {
  active: { status: 'ACTIVE', size: 1 },
  scheduled: { status: 'CANCELLATION_SCHEDULED', size: 3 },
  recentPolicies: { size: 5 },
} satisfies Record<string, PolicySearchQuery>;
export type QuoteKey = keyof typeof quoteQueries;
export type PolicyKey = keyof typeof policyQueries;
export type DashboardData = Partial<
  Record<QuoteKey, Page<QuoteView> | null> & Record<PolicyKey, Page<PolicySummary> | null>
>;
export type Section = keyof DashboardData;
export const quoteKeys = Object.keys(quoteQueries) as QuoteKey[];
export const policyKeys = Object.keys(policyQueries) as PolicyKey[];
