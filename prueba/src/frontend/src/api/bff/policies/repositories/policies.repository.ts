import type { components } from '../../core/backend-api';
import { withQuery, type HttpClient } from '../../core/http-client';
import type { Caller } from '../../shared/caller';
import type { BusinessType, Money, Page } from '@shared/contracts/common.contract';
import type {
  CancelSimulationRequest,
  CancelSimulation,
  EndorseSimulationRequest,
  EndorseSimulation,
  CancelPolicyRequest,
  CancelPolicyResult,
  EndorsePolicyRequest,
  EndorsePolicyResult,
  PolicyCancellation,
  PolicyDetails,
  PolicyDetailsQuery,
  PolicySearchQuery,
  PolicySummary,
  PolicyVersion,
  PremiumMovement,
  PremiumMovementsQuery,
  WithdrawCancellationRequest,
  WithdrawEndorsementResult,
  WithdrawCancellationResult,
} from '@shared/contracts/policy.contract';

/**
 * The backend's /api/policies (Bearer token). Commands forward the browser's
 * Idempotency-Key. Backend DTOs stay in this file: everything returned is a
 * browser contract. The backend authorizes and validates every call; its 4xx
 * Problem Details reach the browser unchanged.
 */
export class PoliciesRepository {
  constructor(private readonly backend: HttpClient) {}

  async search(caller: Caller, query: PolicySearchQuery): Promise<Page<PolicySummary>> {
    const page = await this.backend.get<SummaryPageDto>(caller, withQuery('/api/policies', query));
    return PolicyMapper.toPage(page, PolicyMapper.toSummary);
  }

  async findById(
    caller: Caller,
    policyId: string,
    query: PolicyDetailsQuery,
  ): Promise<PolicyDetails> {
    const details = await this.backend.get<DetailsDto>(
      caller,
      withQuery(policyPath(policyId), query),
    );
    return PolicyMapper.toDetails(details);
  }

  async findMovements(
    caller: Caller,
    policyId: string,
    query: PremiumMovementsQuery,
  ): Promise<Page<PremiumMovement>> {
    const path = withQuery(`${policyPath(policyId)}/movements`, query);
    const page = await this.backend.get<MovementPageDto>(caller, path);
    return PolicyMapper.toPage(page, PolicyMapper.toMovement);
  }

  simulateEndorse(
    caller: Caller,
    policyId: string,
    request: EndorseSimulationRequest,
  ): Promise<EndorseSimulation> {
    return this.backend.post<EndorseSimulation>(
      caller,
      `${policyPath(policyId)}/endorsements/simulation`,
      request,
    );
  }
  simulateCancel(
    caller: Caller,
    policyId: string,
    request: CancelSimulationRequest,
  ): Promise<CancelSimulation> {
    return this.backend.post<CancelSimulation>(
      caller,
      `${policyPath(policyId)}/cancel/simulation`,
      request,
    );
  }
  async endorse(
    caller: Caller,
    policyId: string,
    idempotencyKey: string,
    request: EndorsePolicyRequest,
  ): Promise<EndorsePolicyResult> {
    const result = await this.backend.post<EndorseDto>(
      caller,
      `${policyPath(policyId)}/endorsements`,
      request,
      { idempotencyKey },
    );
    return PolicyMapper.toEndorseResult(result);
  }

  async cancel(
    caller: Caller,
    policyId: string,
    idempotencyKey: string,
    request: CancelPolicyRequest,
  ): Promise<CancelPolicyResult> {
    const result = await this.backend.post<CancelDto>(
      caller,
      `${policyPath(policyId)}/cancel`,
      request,
      { idempotencyKey },
    );
    return PolicyMapper.toCancelResult(result);
  }

  async withdrawEndorsement(
    caller: Caller,
    policyId: string,
    version: number,
    idempotencyKey: string,
    request: WithdrawCancellationRequest,
  ): Promise<WithdrawEndorsementResult> {
    const result = await this.backend.post<WithdrawEndorsementResult>(
      caller,
      `${policyPath(policyId)}/endorsements/${version}/withdraw`,
      request,
      { idempotencyKey },
    );
    return result;
  }

  async withdrawCancellation(
    caller: Caller,
    policyId: string,
    idempotencyKey: string,
    request: WithdrawCancellationRequest,
  ): Promise<WithdrawCancellationResult> {
    const result = await this.backend.post<WithdrawDto>(
      caller,
      `${policyPath(policyId)}/cancellation/withdraw`,
      request,
      { idempotencyKey },
    );
    return PolicyMapper.toWithdrawResult(result);
  }
}

function policyPath(policyId: string): string {
  return `/api/policies/${encodeURIComponent(policyId)}`;
}

// Backend DTOs, generated from the backend's OpenAPI (npm run api:generate).
// They never reach the browser: PolicyMapper copies the documented fields only.
type Schemas = components['schemas'];
type SummaryDto = Schemas['PolicySummary'];
type SummaryPageDto = Schemas['PageResponsePolicySummary'];
type DetailsDto = Schemas['PolicyDetails'];
type VersionDto = Schemas['PolicyVersion'];
type CancellationDto = Schemas['PolicyCancellation'];
type MovementDto = Schemas['PremiumMovement'];
type MovementPageDto = Schemas['PageResponsePremiumMovement'];
type EndorseDto = Schemas['EndorsePolicyResponse'];
type CancelDto = Schemas['CancelPolicyResponse'];
type WithdrawDto = Schemas['WithdrawCancellationResponse'];
type MoneyDto = Schemas['Money'];

/** Backend DTOs → the browser's contracts. Copies only the documented fields. */
const PolicyMapper = {
  toSummary(dto: SummaryDto): PolicySummary {
    return {
      policyId: dto.policyId,
      policyNumber: dto.policyNumber,
      quoteId: dto.quoteId,
      businessName: dto.businessName,
      // Documented by the backend as a string; its values are BUSINESS_TYPES.
      businessType: dto.businessType as BusinessType,
      status: dto.status,
      asOf: dto.asOf,
      coverageStartDate: dto.coverageStartDate,
      coverageEndDate: dto.coverageEndDate,
      currency: dto.currency,
      currentInsuredValue: dto.currentInsuredValue && money(dto.currentInsuredValue),
      currentAnnualPremium: dto.currentAnnualPremium && money(dto.currentAnnualPremium),
      currentVersionNumber: dto.currentVersionNumber,
      latestVersionNumber: dto.latestVersionNumber,
      netPremium: money(dto.netPremium),
      scheduledCancellationDate: dto.scheduledCancellationDate,
      issuedAt: dto.issuedAt,
      projectedAggregateVersion: dto.projectedAggregateVersion,
      projectedAt: dto.projectedAt,
    };
  },

  toDetails(dto: DetailsDto): PolicyDetails {
    return {
      summary: PolicyMapper.toSummary(dto.summary),
      versions: dto.versions.map(PolicyMapper.toVersion),
      latestCancellation:
        dto.latestCancellation && PolicyMapper.toCancellation(dto.latestCancellation),
      issueReason: dto.issueReason,
      issuedBy: dto.issuedBy,
      marketId: dto.marketId,
      marketVersion: dto.marketVersion,
    };
  },

  toVersion(dto: VersionDto): PolicyVersion {
    return {
      versionNumber: dto.versionNumber,
      previousVersionNumber: dto.previousVersionNumber,
      withdrawnAt: dto.withdrawnAt ?? null,
      withdrawnBy: dto.withdrawnBy ?? null,
      withdrawalReason: dto.withdrawalReason ?? null,
      effectiveDate: dto.effectiveDate,
      insuredValue: money(dto.insuredValue),
      annualPremium: money(dto.annualPremium),
      reason: dto.reason,
      aggregateVersion: dto.aggregateVersion,
      createdAt: dto.createdAt,
      createdBy: dto.createdBy,
    };
  },

  toCancellation(dto: CancellationDto): PolicyCancellation {
    return {
      cancellationId: dto.cancellationId,
      status: dto.status,
      effectiveDate: dto.effectiveDate,
      reason: dto.reason,
      requestedAt: dto.requestedAt,
      requestedBy: dto.requestedBy,
      withdrawnAt: dto.withdrawnAt,
      withdrawnBy: dto.withdrawnBy,
      withdrawalReason: dto.withdrawalReason,
    };
  },

  toMovement(dto: MovementDto): PremiumMovement {
    return {
      movementId: dto.movementId,
      type: dto.type,
      amount: money(dto.amount),
      effectiveDate: dto.effectiveDate,
      policyVersionNumber: dto.policyVersionNumber,
      cancellationId: dto.cancellationId,
      relatedMovementId: dto.relatedMovementId,
      reason: dto.reason,
      aggregateVersion: dto.aggregateVersion,
      createdAt: dto.createdAt,
      performedBy: dto.performedBy,
    };
  },

  toPage<D, T>(
    dto: { content: D[]; page: number; size: number; totalElements: number; totalPages: number },
    toItem: (item: D) => T,
  ): Page<T> {
    return {
      content: dto.content.map(toItem),
      page: dto.page,
      size: dto.size,
      totalElements: dto.totalElements,
      totalPages: dto.totalPages,
    };
  },

  toEndorseResult(dto: EndorseDto): EndorsePolicyResult {
    return {
      policyId: dto.policyId,
      policyVersionNumber: dto.policyVersionNumber,
      effectiveDate: dto.effectiveDate,
      annualPremium: dto.annualPremium,
      financialImpact: dto.financialImpact,
      currency: dto.currency,
      aggregateVersion: dto.aggregateVersion,
    };
  },

  toCancelResult(dto: CancelDto): CancelPolicyResult {
    return {
      policyId: dto.policyId,
      cancellationId: dto.cancellationId,
      status: dto.status,
      effectiveDate: dto.effectiveDate,
      refund: dto.refund,
      financialImpact: dto.financialImpact,
      currency: dto.currency,
      aggregateVersion: dto.aggregateVersion,
    };
  },

  toWithdrawResult(dto: WithdrawDto): WithdrawCancellationResult {
    return {
      policyId: dto.policyId,
      cancellationId: dto.cancellationId,
      status: dto.status,
      cancellationEffectiveDate: dto.cancellationEffectiveDate,
      reversalAmount: dto.reversalAmount,
      financialImpact: dto.financialImpact,
      currency: dto.currency,
      aggregateVersion: dto.aggregateVersion,
    };
  },
};

function money(dto: MoneyDto): Money {
  return { amount: dto.amount, currency: dto.currency };
}
