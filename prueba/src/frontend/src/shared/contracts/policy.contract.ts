/**
 * Contracts between the Angular app and the BFF (/api/policies/*). The Angular
 * app imports these types and lists.
 */

import type { BusinessType, Money } from './common.contract';

/**
 * Derived from the dates for `asOf`, never stored. As a search filter, ACTIVE
 * means "in force": it also returns CANCELLATION_SCHEDULED policies.
 */
export const POLICY_STATUSES = [
  'PENDING',
  'ACTIVE',
  'CANCELLATION_SCHEDULED',
  'CANCELLED',
  'EXPIRED',
] as const;
export type PolicyStatus = (typeof POLICY_STATUSES)[number];

/** SCHEDULED or WITHDRAWN as stored; EFFECTIVE derived from the effective date. */
export type PolicyCancellationStatus = 'SCHEDULED' | 'EFFECTIVE' | 'WITHDRAWN';

export type PremiumMovementType =
  | 'ISSUE'
  | 'ENDORSEMENT'
  | 'CANCELLATION'
  | 'ENDORSEMENT_REVERSAL'
  | 'CANCELLATION_REVERSAL'
  | 'ADJUSTMENT';

/**
 * A projected policy evaluated for `asOf` (read model). It may lag behind a
 * command: compare projectedAggregateVersion with the aggregateVersion the
 * command returned.
 */
export interface PolicySummary {
  readonly policyId: string;
  readonly policyNumber: string;
  readonly quoteId: string;
  readonly businessName: string;
  readonly businessType: BusinessType;
  readonly status: PolicyStatus;
  readonly asOf: string;
  /** Inclusive. */
  readonly coverageStartDate: string;
  /** Inclusive: start + 12 months - 1 day. */
  readonly coverageEndDate: string;
  readonly currency: string;
  /** Null when no version is in force on asOf. */
  readonly currentInsuredValue: Money | null;
  readonly currentAnnualPremium: Money | null;
  readonly currentVersionNumber: number | null;
  /** Most recent version, possibly not in force yet. */
  readonly latestVersionNumber: number;
  /** Sum of every premium movement (charges minus refunds); not the annual premium. */
  readonly netPremium: Money;
  readonly scheduledCancellationDate: string | null;
  readonly issuedAt: string;
  readonly projectedAggregateVersion: number;
  readonly projectedAt: string;
}

/** An immutable policy version (issue or endorsement). */
export interface PolicyVersion {
  readonly versionNumber: number;
  readonly withdrawnAt?: string | null;
  readonly withdrawnBy?: string | null;
  readonly withdrawalReason?: string | null;
  readonly previousVersionNumber: number | null;
  /** First day in force. */
  readonly effectiveDate: string;
  readonly insuredValue: Money;
  readonly annualPremium: Money;
  readonly reason: string;
  readonly aggregateVersion: number;
  readonly createdAt: string;
  readonly createdBy: string;
}

/** The latest cancellation request. Withdrawal fields are null unless WITHDRAWN. */
export interface PolicyCancellation {
  readonly cancellationId: string;
  readonly status: PolicyCancellationStatus;
  readonly effectiveDate: string;
  readonly reason: string;
  readonly requestedAt: string;
  readonly requestedBy: string;
  readonly withdrawnAt: string | null;
  readonly withdrawnBy: string | null;
  readonly withdrawalReason: string | null;
}

/** Response of GET /api/policies/{id}. */
export interface PolicyDetails {
  readonly summary: PolicySummary;
  /** Every version, by version number. */
  readonly versions: readonly PolicyVersion[];
  readonly latestCancellation: PolicyCancellation | null;
  readonly issueReason: string;
  readonly issuedBy: string;
  readonly marketId: string;
  readonly marketVersion: number;
}

/** An immutable premium ledger entry. */
export interface PremiumMovement {
  readonly movementId: string;
  readonly type: PremiumMovementType;
  /** Signed: refunds are negative. */
  readonly amount: Money;
  readonly effectiveDate: string;
  readonly policyVersionNumber: number | null;
  readonly cancellationId: string | null;
  /** The movement this one compensates or reverses. */
  readonly relatedMovementId: string | null;
  readonly reason: string;
  readonly aggregateVersion: number;
  readonly createdAt: string;
  readonly performedBy: string;
}

/** Query of GET /api/policies. Every field is optional. */
export interface PolicySearchQuery {
  readonly status?: PolicyStatus;
  /** Exact match. */
  readonly policyNumber?: string;
  /** Case-insensitive prefix. */
  readonly businessName?: string;
  readonly businessType?: BusinessType;
  /** The quote the policy was issued from. */
  readonly quoteId?: string;
  /** Business date the status is evaluated for (YYYY-MM-DD); today when absent. */
  readonly asOf?: string;
  readonly page?: number;
  /** 1 to 100. */
  readonly size?: number;
}

/** Query of GET /api/policies/{id}. */
export interface PolicyDetailsQuery {
  readonly asOf?: string;
}

/** Query of GET /api/policies/{id}/movements (ledger order). */
export interface PremiumMovementsQuery {
  readonly page?: number;
  /** 1 to 100. */
  readonly size?: number;
}

/** Body of POST /api/policies/{id}/endorsements. */
export interface EndorsePolicyRequest {
  /** The new insured value, from effectiveDate on. */
  readonly insuredValue: number;
  /** YYYY-MM-DD */
  readonly effectiveDate: string;
  readonly reason: string;
}

/** Response of POST /api/policies/{id}/endorsements. */
export interface EndorsePolicyResult {
  readonly policyId: string;
  readonly policyVersionNumber: number;
  readonly effectiveDate: string;
  readonly annualPremium: number;
  /** Prorated premium charged (or refunded, negative) by the endorsement. */
  readonly financialImpact: number;
  readonly currency: string;
  readonly aggregateVersion: number;
}

/** Body of POST /api/policies/{id}/cancel. */
export interface CancelPolicyRequest {
  /** YYYY-MM-DD */
  readonly effectiveDate: string;
  readonly reason: string;
}

/** Response of POST /api/policies/{id}/cancel. */
export interface CancelPolicyResult {
  readonly policyId: string;
  readonly cancellationId: string;
  readonly status: string;
  readonly effectiveDate: string;
  /** Prorated refund (positive). */
  readonly refund: number;
  readonly financialImpact: number;
  readonly currency: string;
  readonly aggregateVersion: number;
}

/** Body of POST /api/policies/{id}/cancellation/withdraw. */
export interface WithdrawCancellationRequest {
  readonly reason: string;
}

/** Response of POST /api/policies/{id}/endorsements/{version}/withdraw. */
export interface WithdrawEndorsementResult {
  readonly policyId: string;
  readonly versionNumber: number;
  readonly status: string;
  readonly endorsementEffectiveDate: string;
  /** The premium change reversed by the compensating movement. */
  readonly reversalAmount: number;
  readonly financialImpact: number;
  readonly currency: string;
  readonly aggregateVersion: number;
}

/** Response of POST /api/policies/{id}/cancellation/withdraw. */
export interface WithdrawCancellationResult {
  readonly policyId: string;
  readonly cancellationId: string;
  readonly status: string;
  readonly cancellationEffectiveDate: string;
  /** The refund reversed by the compensating movement. */
  readonly reversalAmount: number;
  readonly financialImpact: number;
  readonly currency: string;
  readonly aggregateVersion: number;
}

interface SimulationTerm {
  readonly policyId: string;
  readonly effectiveDate: string;
  readonly termStart: string;
  readonly termEnd: string;
  readonly termDays: number;
  readonly remainingDays: number;
  readonly currency: string;
}
export interface EndorsementBreakdown {
  readonly insuredValue: number;
  readonly basePremium: number;
  readonly riskLoading: number;
  readonly riskLoadingApplied: boolean;
  readonly minimumPremiumAdjustment: number;
  readonly annualPremium: number;
}
export interface EndorseSimulation extends SimulationTerm {
  readonly businessType: BusinessType;
  readonly ratePerMille: number;
  readonly minimumPremium: number;
  readonly riskLoadingThreshold: number;
  readonly riskLoadingFactor: number;
  readonly annualPremiumDifference: number;
  readonly currentBreakdown: EndorsementBreakdown;
  readonly newBreakdown: EndorsementBreakdown;

  readonly currentInsuredValue: number;
  readonly newInsuredValue: number;
  readonly currentAnnualPremium: number;
  readonly newAnnualPremium: number;
  readonly financialImpact: number;
}
export interface CancelSimulation extends SimulationTerm {
  readonly annualPremium: number;
  readonly refund: number;
}
export type EndorseSimulationRequest = Omit<EndorsePolicyRequest, 'reason'>;
export type CancelSimulationRequest = Omit<CancelPolicyRequest, 'reason'>;
