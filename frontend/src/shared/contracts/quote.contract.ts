/**
 * Contracts between the Angular app and the BFF (/api/quotes/*). The Angular
 * app imports these types and lists.
 */

import type { BusinessType, Money } from './common.contract';

/** EXPIRED is derived from the validity end when the quote is read. */
export const QUOTE_STATUSES = ['OPEN', 'ISSUED', 'EXPIRED'] as const;
export type QuoteStatus = (typeof QUOTE_STATUSES)[number];

export const QUOTE_REVIEW_STATUSES = ['NOT_REQUIRED', 'PENDING', 'APPROVED', 'REJECTED'] as const;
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

export function normalizedBusinessId(type: BusinessIdType, number: string): string | null {
  switch (type) {
    case 'NIT': {
      if (!/^[0-9]{8,10}-?[0-9]$/.test(number)) return null;
      const digits = number.replace('-', '');
      const base = digits.slice(0, -1);
      const weights = [3, 7, 13, 17, 19, 23, 29, 37, 41, 43, 47, 53, 59, 67, 71];
      const r = [...base].reverse().reduce((sum, n, i) => sum + Number(n) * weights[i], 0) % 11;
      const check = r > 1 ? 11 - r : r;
      return Number(digits.at(-1)) === check ? base + '-' + check : null;
    }
    case 'VAT':
      return /^[A-Za-z]{2}[A-Za-z0-9]{2,13}$/.test(number) ? number.toUpperCase() : null;
    case 'EIN':
      return /^[0-9]{2}-?[0-9]{7}$/.test(number)
        ? number.slice(0, 2) + '-' + number.replace('-', '').slice(2)
        : null;
    case 'OTHER':
      return /^[A-Za-z0-9-]{3,20}$/.test(number) ? number : null;
  }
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
