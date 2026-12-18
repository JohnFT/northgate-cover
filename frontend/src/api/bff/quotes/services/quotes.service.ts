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
import type { QuotesRepository } from '../repositories/quotes.repository';

/**
 * Quote use cases. Today each one is a single backend call; orchestration
 * (several calls, aggregation for a page) goes here, never in the controller
 * or the repository.
 */
export class QuotesService {
  constructor(private readonly quotes: QuotesRepository) {}

  search(caller: Caller, query: QuoteSearchQuery): Promise<Page<QuoteView>> {
    return this.quotes.search(caller, query);
  }

  findById(caller: Caller, quoteId: string): Promise<QuoteView> {
    return this.quotes.findById(caller, quoteId);
  }

  markets(caller: Caller): Promise<QuoteMarkets> {
    return this.quotes.markets(caller);
  }

  simulate(caller: Caller, request: QuoteSimulationRequest): Promise<QuoteSimulation> {
    return this.quotes.simulate(caller, request);
  }

  create(
    caller: Caller,
    idempotencyKey: string,
    request: CreateQuoteRequest,
  ): Promise<QuoteCommandResult> {
    return this.quotes.create(caller, idempotencyKey, request);
  }

  approve(
    caller: Caller,
    quoteId: string,
    key: string,
    request: QuoteDecisionRequest,
  ): Promise<QuoteCommandResult> {
    return this.quotes.approve(caller, quoteId, key, request);
  }

  reject(
    caller: Caller,
    quoteId: string,
    key: string,
    request: QuoteDecisionRequest,
  ): Promise<QuoteCommandResult> {
    return this.quotes.reject(caller, quoteId, key, request);
  }

  issuePolicy(
    caller: Caller,
    quoteId: string,
    key: string,
    request: QuoteDecisionRequest,
  ): Promise<PolicyIssuedResult> {
    return this.quotes.issuePolicy(caller, quoteId, key, request);
  }
}
