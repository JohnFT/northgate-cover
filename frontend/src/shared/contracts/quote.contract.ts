/**
 * Contracts between the Angular app and the BFF (/api/quotes/*). The Angular
 * app imports these types and lists.
 */

export const BUSINESS_TYPES = ['OFFICE', 'RETAIL_SHOP', 'RESTAURANT', 'WORKSHOP'] as const;
export type BusinessType = (typeof BUSINESS_TYPES)[number];

/** EXPIRED is derived from the validity end when the quote is read. */
export const QUOTE_STATUSES = ['OPEN', 'ISSUED', 'EXPIRED'] as const;
export type QuoteStatus = (typeof QUOTE_STATUSES)[number];

export const QUOTE_REVIEW_STATUSES = ['NOT_REQUIRED', 'PENDING', 'APPROVED', 'REJECTED'] as const;
export type QuoteReviewStatus = (typeof QUOTE_REVIEW_STATUSES)[number];

export interface Money {
  readonly amount: number;
  readonly currency: string;
}

/**
 * A projected quote (read model). It may lag behind a command: compare
 * projectedAggregateVersion with the aggregateVersion the command returned.
 */
export interface QuoteView {
  readonly quoteId: string;
  readonly businessName: string;
  readonly businessType: BusinessType;
  readonly insuredValue: Money;
  readonly annualPremium: Money;
  readonly status: QuoteStatus;
  readonly reviewStatus: QuoteReviewStatus;
  readonly manualReviewRequired: boolean;
  readonly startDate: string;
  readonly createdAt: string;
  readonly expiresAt: string;
  readonly reviewedAt: string | null;
  readonly issuedAt: string | null;
  readonly policyId: string | null;
  readonly marketId: string;
  readonly marketVersion: number;
  readonly projectedAggregateVersion: number;
  readonly projectedAt: string;
  readonly evaluatedAt: string;
}

/** Zero-based page, newest first. */
export interface Page<T> {
  readonly content: readonly T[];
  readonly page: number;
  readonly size: number;
  readonly totalElements: number;
  readonly totalPages: number;
}

/** Query of GET /api/quotes. Every field is optional. */
export interface QuoteSearchQuery {
  readonly status?: QuoteStatus;
  readonly reviewStatus?: QuoteReviewStatus;
  readonly businessType?: BusinessType;
  /** Case-insensitive prefix. */
  readonly businessName?: string;
  readonly page?: number;
  /** 1 to 100. */
  readonly size?: number;
}

/** Body of POST /api/quotes. */
export interface CreateQuoteRequest {
  readonly businessName: string;
  readonly businessType: BusinessType;
  readonly insuredValue: number;
  /** YYYY-MM-DD */
  readonly startDate: string;
  /** 1 to 30; the backend default when absent. */
  readonly validityDays?: number;
  readonly reason: string;
}

/** Body of POST /api/quotes/{id}/approve, /reject and /issue. */
export interface QuoteDecisionRequest {
  readonly reason: string;
}

/** Response of POST /api/quotes, /approve and /reject. */
export interface QuoteCommandResult {
  readonly quoteId: string;
  readonly aggregateVersion: number;
}

/** Response of POST /api/quotes/{id}/issue. */
export interface PolicyIssuedResult {
  readonly policyId: string;
  readonly aggregateVersion: number;
}
