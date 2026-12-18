/**
 * Contracts between the Angular app and the BFF (/api/quotes/*). The Angular
 * app imports these types and lists.
 */

import type { BusinessType, Money } from './common.contract';

/** EXPIRED is derived from the validity end when the quote is read. */
export const QUOTE_STATUSES = ['OPEN', 'ISSUED', 'EXPIRED'] as const;
export type QuoteStatus = (typeof QUOTE_STATUSES)[number];

export const QUOTE_REVIEW_STATUSES = ['NOT_REQUIRED', 'PENDING', 'APPROVED', 'REJECTED'] as const;
export const reviewFilters = {
  pending: { status: 'OPEN', reviewStatus: 'PENDING' },
  history: { reviewStatus: ['APPROVED', 'REJECTED'] },
} as const satisfies Record<string, QuoteSearchQuery>;

export type QuoteReviewStatus = (typeof QUOTE_REVIEW_STATUSES)[number];

/**
 * A projected quote (read model). It may lag behind a command: compare
 * projectedAggregateVersion with the aggregateVersion the command returned.
 */
export interface QuoteView {
  readonly businessIdType: BusinessIdType | null;
  readonly businessIdNumber: string | null;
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
  /** Full name of the user who created the quote. */
  readonly createdByName: string | null;
  /** Full name of the user who approved or rejected the quote. */
  readonly reviewedByName: string | null;
  /** Reason given with the review decision. */
  readonly reviewReason: string | null;
  readonly issuedAt: string | null;
  readonly policyId: string | null;
  readonly marketId: string;
  readonly marketVersion: number;
  readonly projectedAggregateVersion: number;
  readonly projectedAt: string;
  readonly evaluatedAt: string;
}

/** Query of GET /api/quotes. Every field is optional. */
export interface QuoteSearchQuery {
  readonly businessIdNumber?: string;
  readonly readyToIssue?: boolean;
  readonly status?: QuoteStatus;
  readonly reviewStatus?: QuoteReviewStatus | readonly QuoteReviewStatus[];
  readonly businessType?: BusinessType;
  /** Case-insensitive prefix. */
  readonly businessName?: string;
  readonly page?: number;
  /** 1 to 100. */
  readonly size?: number;
}

/** Body of POST /api/quotes. */
export interface CreateQuoteRequest {
  readonly businessIdType: BusinessIdType;
  readonly businessIdNumber: string;
  readonly currency?: string;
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

export const BUSINESS_ID_TYPES = ['NIT', 'VAT', 'EIN', 'OTHER'] as const;
export type BusinessIdType = (typeof BUSINESS_ID_TYPES)[number];

export interface QuoteMarket extends Omit<QuoteSimulation, 'options'> {
  readonly rates: Record<BusinessType, number>;
}
export interface QuoteMarkets {
  readonly defaultCurrency: string;
  readonly markets: QuoteMarket[];
}

/** Most characters a company identification number may have. Only the length is checked. */
export const BUSINESS_ID_MAX_LENGTH = 20;

/** The number as stored (trimmed), or null when it is empty or too long. */
export function normalizedBusinessId(number: string): string | null {
  const value = number.trim();
  return value && value.length <= BUSINESS_ID_MAX_LENGTH ? value : null;
}

export interface QuoteSimulationRequest {
  readonly currency?: string;
  readonly businessType: BusinessType;
  readonly insuredValues: number[];
}

export interface QuoteSimulationOption {
  readonly insuredValue: number;
  readonly basePremium: number;
  readonly riskLoading: number;
  readonly minimumPremiumAdjustment: number;
  readonly annualPremium: number;
  readonly riskLoadingApplied: boolean;
  readonly manualReviewRequired: boolean;
}

export interface QuoteSimulation {
  readonly marketId: string;
  readonly marketVersion: number;
  readonly currency: string;
  readonly minimumInsuredValue: number;
  readonly maximumInsuredValue: number;
  readonly minimumPremium: number;
  readonly riskLoadingThreshold: number;
  readonly riskLoadingFactor: number;
  readonly manualReviewThreshold: number;
  readonly startDateWindowDays: number;
  readonly coverageMonths: number;
  readonly options: QuoteSimulationOption[];
}
