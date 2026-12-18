import type { components } from '../../core/backend-api';
import { withQuery, type HttpClient } from '../../core/http-client';
import type { Caller } from '../../shared/caller';
import type { Page } from '@shared/contracts/common.contract';
import type {
  QuoteMarkets,
  QuoteSimulationRequest,
  QuoteSimulation,
  CreateQuoteRequest,
  PolicyIssuedResult,
  QuoteCommandResult,
  QuoteDecisionRequest,
  QuoteSearchQuery,
  QuoteView,
} from '@shared/contracts/quote.contract';

/**
 * The backend's /api/quotes (Bearer token). Commands forward the browser's
 * Idempotency-Key, so a retried command is replayed by the backend instead of
 * running twice. Backend DTOs stay in this file: everything returned is a
 * browser contract. The backend authorizes and validates every call; its 4xx
 * Problem Details reach the browser unchanged.
 */
export class QuotesRepository {
  constructor(private readonly backend: HttpClient) {}

  async search(caller: Caller, query: QuoteSearchQuery): Promise<Page<QuoteView>> {
    const page = await this.backend.get<PageDto>(caller, withQuery('/api/quotes', query));
    return QuoteMapper.toPage(page);
  }

  async findById(caller: Caller, quoteId: string): Promise<QuoteView> {
    return QuoteMapper.toView(await this.backend.get<QuoteViewDto>(caller, quotePath(quoteId)));
  }

  markets(caller: Caller): Promise<QuoteMarkets> {
    return this.backend.get<QuoteMarkets>(caller, '/api/quotes/markets');
  }

  simulate(caller: Caller, request: QuoteSimulationRequest): Promise<QuoteSimulation> {
    return this.backend.post<QuoteSimulation>(caller, '/api/quotes/simulations', request);
  }

  async create(
    caller: Caller,
    idempotencyKey: string,
    request: CreateQuoteRequest,
  ): Promise<QuoteCommandResult> {
    const result = await this.backend.post<QuoteCommandResultDto>(caller, '/api/quotes', request, {
      idempotencyKey,
    });
    return QuoteMapper.toCommandResult(result);
  }

  async approve(
    caller: Caller,
    quoteId: string,
    idempotencyKey: string,
    request: QuoteDecisionRequest,
  ): Promise<QuoteCommandResult> {
    const result = await this.backend.post<QuoteCommandResultDto>(
      caller,
      `${quotePath(quoteId)}/approve`,
      request,
      { idempotencyKey },
    );
    return QuoteMapper.toCommandResult(result);
  }

  async reject(
    caller: Caller,
    quoteId: string,
    idempotencyKey: string,
    request: QuoteDecisionRequest,
  ): Promise<QuoteCommandResult> {
    const result = await this.backend.post<QuoteCommandResultDto>(
      caller,
      `${quotePath(quoteId)}/reject`,
      request,
      { idempotencyKey },
    );
    return QuoteMapper.toCommandResult(result);
  }

  async issuePolicy(
    caller: Caller,
    quoteId: string,
    idempotencyKey: string,
    request: QuoteDecisionRequest,
  ): Promise<PolicyIssuedResult> {
    const result = await this.backend.post<PolicyIssuedDto>(
      caller,
      `${quotePath(quoteId)}/issue`,
      request,
      { idempotencyKey },
    );
    return QuoteMapper.toPolicyIssued(result);
  }
}

function quotePath(quoteId: string): string {
  return `/api/quotes/${encodeURIComponent(quoteId)}`;
}

// Backend DTOs, generated from the backend's OpenAPI (npm run api:generate).
// They never reach the browser: QuoteMapper copies the documented fields only.
type QuoteViewDto = components['schemas']['QuoteView'];
type PageDto = components['schemas']['PageResponseQuoteView'];
/** POST /api/quotes, /approve and /reject response body (same shape). */
type QuoteCommandResultDto = components['schemas']['CreateQuoteResponse'];
type PolicyIssuedDto = components['schemas']['IssuePolicyResponse'];

/** Backend DTOs → the browser's contracts. Copies only the documented fields. */
const QuoteMapper = {
  toView(dto: QuoteViewDto): QuoteView {
    return {
      quoteId: dto.quoteId,
      businessName: dto.businessName,
      businessIdType: dto.businessIdType ?? null,
      businessIdNumber: dto.businessIdNumber ?? null,
      businessType: dto.businessType,
      insuredValue: { amount: dto.insuredValue.amount, currency: dto.insuredValue.currency },
      annualPremium: { amount: dto.annualPremium.amount, currency: dto.annualPremium.currency },
      status: dto.status,
      reviewStatus: dto.reviewStatus,
      manualReviewRequired: dto.manualReviewRequired,
      startDate: dto.startDate,
      createdAt: dto.createdAt,
      expiresAt: dto.expiresAt,
      reviewedAt: dto.reviewedAt,
      createdByName: dto.createdByName ?? null,
      reviewedByName: dto.reviewedByName ?? null,
      reviewReason: dto.reviewReason ?? null,
      issuedAt: dto.issuedAt,
      policyId: dto.policyId,
      marketId: dto.marketId,
      marketVersion: dto.marketVersion,
      projectedAggregateVersion: dto.projectedAggregateVersion,
      projectedAt: dto.projectedAt,
      evaluatedAt: dto.evaluatedAt,
    };
  },

  toPage(dto: PageDto): Page<QuoteView> {
    return {
      content: dto.content.map(QuoteMapper.toView),
      page: dto.page,
      size: dto.size,
      totalElements: dto.totalElements,
      totalPages: dto.totalPages,
    };
  },

  toCommandResult(dto: QuoteCommandResultDto): QuoteCommandResult {
    return { quoteId: dto.quoteId, aggregateVersion: dto.aggregateVersion };
  },

  toPolicyIssued(dto: PolicyIssuedDto): PolicyIssuedResult {
    return { policyId: dto.policyId, aggregateVersion: dto.aggregateVersion };
  },
};
