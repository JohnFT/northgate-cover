import type { Page } from '@shared/contracts/common.contract';
import type { Locale, PageContent, PageId } from '@shared/contracts/content.contract';
import type { DashboardData } from '@shared/contracts/dashboard';
import type { QuoteView } from '@shared/contracts/quote.contract';
import type { PolicyDetails, PolicySummary } from '@shared/contracts/policy.contract';
import type { CurrentUser } from '@shared/contracts/session.contract';
import type { RoleView } from '@shared/contracts/user.contract';

/** The workspace data of a page load. Only browser-safe values: they cross hydration. */
export interface WorkspaceData {
  readonly user: CurrentUser | null;
  readonly dashboard?: DashboardData;
  readonly quotes?: Page<QuoteView> | null;
  readonly policies?: Page<PolicySummary> | null;
  readonly quote?: QuoteView | null;
  readonly policy?: PolicyDetails | null;
}

/** What the BFF hands to a server render (REQUEST_CONTEXT). */
export interface SsrRequestContext extends WorkspaceData {
  /** The language of the request (cookie, then Accept-Language). */
  readonly locale: Locale;
  /**
   * The content of a page for this request's user, without HTTP. Runs in the
   * server; TanStack Query transfers its result, never the function.
   */
  readonly content: <P extends PageId>(page: P, locale: Locale) => Promise<PageContent<P>>;
  /**
   * The role catalog for this request's user, without HTTP; only for users
   * who can assign roles. Like content, TanStack Query transfers the result.
   */
  readonly roles?: () => Promise<readonly RoleView[]>;
}
