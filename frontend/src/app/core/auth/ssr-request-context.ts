import type { Page, QuoteView } from '@shared/contracts/quote.contract';
import type { CurrentUser } from '@shared/contracts/session.contract';

/**
 * Passed by src/api/ssr/ssr.handler.ts to AngularNodeAppEngine.handle() and read through
 * REQUEST_CONTEXT. It must never contain tokens: everything here can end up
 * in the rendered HTML through TransferState.
 */
export interface SsrRequestContext {
  readonly quotes?: Page<QuoteView> | null;
  readonly user: CurrentUser | null;
}
