import type { BackendName } from './session.contract';
import type { Catalog } from './content-catalog.contract';

export type { AuthPanel, Catalog } from './content-catalog.contract';

/** Languages the BFF serves page content in. The first is the fallback. */
export const LOCALES = ['es', 'en'] as const;
export type Locale = (typeof LOCALES)[number];

export function isLocale(value: unknown): value is Locale {
  return typeof value === 'string' && (LOCALES as readonly string[]).includes(value);
}

/** Cookie holding the chosen language (readable by the page: not a secret). */
export const LOCALE_COOKIE = 'ng-locale';

/**
 * The pages the BFF serves content for, and what each may show depending on
 * the user's backend permissions. The answer is a UI convenience: the backend
 * authorizes every call again.
 */
export const PAGE_PERMISSIONS = {
  login: {},
  forgotPassword: {},
  changePassword: {},
  shell: {
    quotes: ['QUOTE_READ'],
    policies: ['POLICY_READ'],
    riskReview: ['QUOTE_READ'],
    createUser: ['USER_CREATE', 'CREDENTIALS_CREATE', 'ROLE_ASSIGN'],
  },
  overview: {
    readQuotes: ['QUOTE_READ'],
    readPolicies: ['POLICY_READ'],
    createQuote: ['QUOTE_CREATE'],
    issuePolicy: ['POLICY_ISSUE'],
  },
  quotes: { createQuote: ['QUOTE_CREATE'] },
  policies: {},
  record: {
    readQuotes: ['QUOTE_READ'],
    readPolicies: ['POLICY_READ'],
    createQuote: ['QUOTE_CREATE'],
    issuePolicy: ['POLICY_ISSUE'],
    approveQuote: ['QUOTE_APPROVE'],
    rejectQuote: ['QUOTE_REJECT'],
    endorsePolicy: ['POLICY_ENDORSE'],
    cancelPolicy: ['POLICY_CANCEL'],
    withdrawCancellation: ['POLICY_WITHDRAW_CANCELLATION'],
  },
  createUser: {},
} as const satisfies Record<string, Record<string, readonly string[]>>;

export type PageId = keyof typeof PAGE_PERMISSIONS;
export const PAGE_IDS = Object.keys(PAGE_PERMISSIONS) as PageId[];

/** How numbers, money and dates are shown. */
export interface ContentFormat {
  /** BCP 47 tag for Intl, e.g. es-ES. */
  readonly locale: string;
  /** Currency of new quotations (the backend market's). Existing amounts carry their own. */
  readonly currency: string;
  /** Dates come from the backend in UTC and are shown in UTC. */
  readonly timeZone: string;
}

export type PageTexts<P extends PageId> = Catalog['pages'][P];
export type CommonTexts = Catalog['common'];
export type PagePermissions<P extends PageId> = {
  readonly [K in keyof (typeof PAGE_PERMISSIONS)[P]]: boolean;
};

/** GET /api/content/pages/:page: everything a page shows that is not business data. */
export interface PageContent<P extends PageId = PageId> {
  readonly page: P;
  readonly locale: Locale;
  readonly texts: PageTexts<P>;
  readonly common: CommonTexts;
  readonly format: ContentFormat;
  readonly permissions: PagePermissions<P>;
  /** Backends a sign-in can choose, the default first. */
  readonly backends: readonly BackendName[];
}
