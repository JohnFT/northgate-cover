import type { BusinessType } from './common.contract';
import type { Locale } from './content.contract';
import type { PolicyStatus, PremiumMovementType } from './policy.contract';
import type { QuoteReviewStatus, QuoteStatus } from './quote.contract';
import type { MarketPeriodStatus } from './market.contract';
import type { DocumentType, Role } from './user.contract';

/** The side panel of the sign-in pages. */
export interface AuthPanel {
  readonly badge: string;
  readonly tag: string;
  readonly copy: string;
  readonly stats: readonly { readonly label: string; readonly value: string }[];
}

/**
 * Every text the pages show, per language: the BFF keeps one catalog per
 * language (src/api/bff/content/catalogs) and serves one page at a time.
 * Placeholders in braces ({name}) are filled in by the page.
 */
export interface Catalog {
  readonly common: {
    readonly requiredFields: string;
    readonly brand: string;
    readonly platform: string;
    readonly footer: string;
    readonly language: string;
    readonly locales: Record<Locale, string>;
    readonly actions: {
      readonly retry: string;
      readonly search: string;
      readonly previous: string;
      readonly next: string;
      readonly cancel: string;
    };
    readonly loading: string;
    readonly unavailable: string;
    readonly none: string;
    readonly pageOf: string;
    readonly quoteStatus: Record<QuoteStatus, string>;
    readonly reviewStatus: Record<QuoteReviewStatus, string>;
    readonly policyStatus: Record<PolicyStatus, string>;
    readonly businessType: Record<BusinessType, string>;
  };
  readonly pages: {
    readonly login: {
      readonly title: string;
      readonly heading: string;
      readonly intro: string;
      readonly username: string;
      readonly usernamePlaceholder: string;
      readonly password: string;
      readonly passwordPlaceholder: string;
      readonly forgot: string;
      readonly showPassword: string;
      readonly hidePassword: string;
      readonly required: string;
      readonly submit: string;
      readonly submitting: string;
      readonly passwordChanged: string;
      readonly footnote: string;
      readonly errors: {
        readonly invalid: string;
        readonly tooMany: string;
        readonly expired: string;
        readonly unavailable: string;
      };
      readonly panel: AuthPanel;
    };
    readonly forgotPassword: {
      readonly title: string;
      readonly back: string;
      readonly heading: string;
      readonly intro: string;
      readonly login: string;
      readonly loginPlaceholder: string;
      readonly required: string;
      readonly submit: string;
      readonly submitting: string;
      readonly sent: string;
      readonly tryAgain: string;
      readonly errors: {
        readonly tooMany: string;
        readonly expired: string;
        readonly unavailable: string;
      };
      readonly panel: AuthPanel;
    };
    readonly changePassword: {
      readonly title: string;
      readonly headingRequired: string;
      readonly heading: string;
      readonly introRequired: string;
      readonly intro: string;
      readonly temporaryPassword: string;
      readonly currentPassword: string;
      readonly newPassword: string;
      readonly newPasswordPlaceholder: string;
      readonly confirmPassword: string;
      readonly showPasswords: string;
      readonly submit: string;
      readonly submitting: string;
      readonly signOut: string;
      readonly validation: {
        readonly required: string;
        readonly tooShort: string;
        readonly mismatch: string;
        readonly reused: string;
      };
      readonly errors: {
        readonly invalidPassword: string;
        readonly policy: string;
        readonly reuse: string;
        readonly locked: string;
        readonly tooMany: string;
        readonly expired: string;
        readonly unavailable: string;
      };
      readonly panel: AuthPanel;
    };
    readonly shell: {
      readonly home: string;
      readonly filter: string;
      readonly quickJump: string;
      readonly openNavigation: string;
      readonly closeNavigation: string;
      readonly toggleSidebar: string;
      readonly theme: string;
      readonly changePassword: string;
      readonly signOut: string;
      readonly groups: {
        readonly workspace: string;
        readonly risk: string;
        readonly administration: string;
      };
      readonly links: {
        readonly dashboard: string;
        readonly quotes: string;
        readonly policies: string;
        readonly riskReview: string;
        readonly createUser: string;
        readonly markets: string;
      };
      readonly breadcrumbs: {
        readonly endorse: string;
        readonly cancel: string;

        readonly users: string;
        readonly markets: string;
        readonly all: string;
        readonly newQuote: string;
        readonly quote: string;
        readonly policy: string;
      };
    };
    readonly overview: {
      readonly title: string;
      readonly welcome: string;
      readonly intro: string;
      readonly refresh: string;
      readonly newQuote: string;
      readonly noAccess: string;
      readonly tracker: {
        readonly updating: string;
        readonly delayed: string;
        readonly checkAgain: string;
      };
      readonly cards: {
        readonly active: string;
        readonly open: string;
        readonly pending: string;
        readonly issued: string;
      };
      readonly groups: {
        readonly ready: string;
        readonly pending: string;
        readonly rejected: string;
        readonly expired: string;
        readonly scheduled: string;
      };
      readonly attention: string;
      readonly allClear: string;
      readonly groupUnavailable: string;
      readonly cancellationScheduled: string;
      readonly dateUnavailable: string;
      readonly reviewed: string;
      readonly expired: string;
      readonly expires: string;
      readonly viewPolicy: string;
      readonly reviewAndIssue: string;
      readonly viewQuote: string;
      readonly replaceQuote: string;
      readonly quickActions: string;
      readonly quick: {
        readonly newQuote: string;
        readonly ready: string;
        readonly policies: string;
        readonly scheduled: string;
      };
      readonly recentQuotes: string;
      readonly allQuotes: string;
      readonly quoteColumns: {
        readonly businessName: string;
        readonly businessType: string;
        readonly insuredValue: string;
        readonly annualPremium: string;
        readonly status: string;
        readonly review: string;
        readonly created: string;
      };
      readonly noQuotes: string;
      readonly quotesUnavailable: string;
      readonly recentPolicies: string;
      readonly allPolicies: string;
      readonly policyColumns: {
        readonly number: string;
        readonly businessName: string;
        readonly annualPremium: string;
        readonly start: string;
        readonly end: string;
        readonly status: string;
      };
      readonly noPolicies: string;
      readonly policiesUnavailable: string;
    };
    readonly quotes: {
      readonly title: string;
      readonly reviewTitle: string;
      readonly heading: string;
      readonly newQuote: string;
      readonly reviewHeading: string;
      readonly intro: string;
      readonly pending: string;
      readonly history: string;
      readonly historyIntro: string;
      readonly historyEmpty: string;
      readonly decision: string;
      readonly reviewedAt: string;
      readonly reviewedBy: string;
      readonly reviewReason: string;
      readonly reviewIntro: string;
      readonly filters: {
        readonly name: string;
        readonly namePlaceholder: string;
        readonly type: string;
        readonly allTypes: string;
        readonly eligibility: string;
        readonly any: string;
        readonly ready: string;
        readonly status: string;
        readonly allStatuses: string;
        readonly review: string;
        readonly allReviews: string;
      };
      readonly loading: string;
      readonly errors: {
        readonly denied: string;
        readonly unavailable: string;
      };
      readonly columns: {
        readonly business: string;
        readonly insuredValue: string;
        readonly annualPremium: string;
        readonly status: string;
        readonly review: string;
        readonly start: string;
      };
      readonly details: {
        readonly details: string;
        readonly open: string;
        readonly id: string;
        readonly created: string;
        readonly expires: string;
        readonly market: string;
        readonly policyId: string;
      };
      readonly empty: string;
      readonly total: string;
    };
    readonly policies: {
      readonly title: string;
      readonly heading: string;
      readonly intro: string;
      readonly filters: {
        readonly name: string;
        readonly number: string;
        readonly status: string;
        readonly allStatuses: string;
      };
      readonly activeNote: string;
      readonly columns: {
        readonly number: string;
        readonly businessName: string;
        readonly annualPremium: string;
        readonly start: string;
        readonly end: string;
        readonly status: string;
        readonly cancellation: string;
      };
      readonly empty: string;
      readonly total: string;
      readonly unavailable: string;
    };
    readonly record: {
      readonly titles: {
        readonly quote: string;
        readonly policy: string;
        readonly create: string;
      };
      readonly back: string;
      readonly headings: {
        readonly quote: string;
        readonly policy: string;
        readonly create: string;
      };
      readonly failed: string;
      readonly policy: {
        readonly number: string;
        readonly coverage: string;
        readonly annualPremium: string;
        readonly issued: string;
        readonly cancellation: string;
        readonly quote: string;
      };
      readonly quote: {
        readonly businessType: string;
        readonly review: string;
        readonly rejectionReason: string;
        readonly rejectionUnavailable: string;
        readonly insuredValue: string;
        readonly annualPremium: string;
        readonly start: string;
        readonly created: string;
        readonly expires: string;
        readonly policy: string;
        readonly viewPolicy: string;
      };
      readonly replacement: string;
      readonly detail: {
        readonly quoteSubtitle: string;
        readonly policySubtitle: string;
        readonly information: string;
        readonly informationHint: string;
        readonly policyInformation: string;
        readonly policyOverview: string;
        readonly policyHint: string;
        readonly state: string;
        readonly stateHint: string;
        readonly readyText: string;
        readonly rejected: string;
        readonly rejectedText: string;
        readonly expired: string;
        readonly expiredText: string;
        readonly pastStart: string;
        readonly pastStartText: string;
        readonly issued: string;
        readonly issuedText: string;
        readonly decision: string;
        readonly decisionHint: string;
        readonly issueHint: string;
        readonly approve: string;
        readonly reject: string;
        readonly approved: string;
        readonly fromThis: string;
        readonly created: string;
        readonly createdBy: string;
        readonly reviewed: string;
        readonly reviewedBy: string;
        readonly reviewReason: string;
        readonly business: string;
        readonly companyId: string;
        readonly versions: string;
        readonly versionsHint: string;
        readonly version: string;
        readonly effective: string;
        readonly netPremium: string;
        readonly issuedBy: string;
        readonly market: string;
        readonly noCoverage: string;
      };
      readonly wizard: {
        readonly simulation: string;
        readonly explore: string;
        readonly budget: string;
        readonly companyId: string;
        readonly idNumber: string;
        readonly currencyError: string;
        readonly idError: string;
        readonly idLabels: Record<'VAT' | 'NIT' | 'EIN' | 'OTHER', string>;
        readonly idHint: string;
        readonly budgetHint: string;
        readonly minimum: string;
        readonly minimumHint: string;
        readonly recalculate: string;
        readonly options: string;
        readonly adjust: string;
        readonly option: string;
        readonly recommended: string;
        readonly insured: string;
        readonly base: string;
        readonly loadingRate: string;
        readonly adjustment: string;
        readonly annual: string;
        readonly month: string;
        readonly approx: string;
        readonly automatic: string;
        readonly chart: string;
        readonly threshold: string;
        readonly suggested: string;
        readonly criteria: string;
        readonly fitsMinimum: string;
        readonly fitsBudget: string;
        readonly none: string;
        readonly about: string;
        readonly notice: string;
        readonly skip: string;
        readonly continueReview: string;
        readonly simulationError: string;
        readonly business: string;
        readonly coverage: string;
        readonly review: string;
        readonly result: string;
        readonly next: string;
        readonly back: string;
        readonly edit: string;
        readonly currency: string;
        readonly duration: string;
        readonly months: string;
        readonly end: string;
        readonly range: string;
        readonly dates: string;
        readonly reason: string;
        readonly ready: string;
        readonly pending: string;
        readonly explain: string;
        readonly risk: string;
        readonly details: string;
        readonly list: string;
        readonly another: string;
        readonly saved: string;
        readonly sync: string;
        readonly refresh: string;
        readonly leave: string;
        readonly unknown: string;
        readonly status: string;
        readonly subtitle: string;
        readonly summary: string;
        readonly progress: string;
        readonly entered: string;
        readonly incomplete: string;
        readonly empty: string;
        readonly businessTitle: string;
        readonly businessHint: string;
        readonly example: string;
        readonly OFFICE: string;
        readonly RETAIL_SHOP: string;
        readonly RESTAURANT: string;
        readonly WORKSHOP: string;
        readonly reset: string;
        readonly coverageTitle: string;
        readonly coverageHint: string;
        readonly start: string;
        readonly dateHint: string;
        readonly reviewTitle: string;
        readonly reviewHint: string;
        readonly assessment: string;
        readonly created: string;
        readonly success: string;
        readonly manual: string;
        readonly validity: string;
        readonly days: string;
        readonly day: string;
        readonly id: string;
        readonly riskReview: string;
      };
      readonly form: {
        readonly issueHeading: string;
        readonly businessName: string;
        readonly businessType: string;
        readonly insuredValue: string;
        readonly start: string;
        readonly reason: string;
        readonly required: string;
        readonly saving: string;
        readonly create: string;
        readonly issue: string;
      };
      readonly errors: {
        readonly permissions: string;
        readonly invalid: string;
        readonly unconfirmed: string;
      };
      /** Endorsement, cancellation and withdrawal forms and the premium ledger of a policy. */
      readonly screen: {
        readonly endorse: string;
        readonly cancel: string;
        readonly cancelPolicy: string;
        readonly overview: string;
        readonly endorsements: string;
        readonly movements: string;
        readonly history: string;
        readonly overviewHint: string;
        readonly currentVersion: string;
        readonly futureVersion: string;
        readonly pastVersion: string;
        readonly empty: string;
        readonly endorseLead: string;
        readonly cancelLead: string;
        readonly endorseInfo: string;
        readonly cancelInfo: string;
        readonly endorseHint: string;
        readonly cancelHint: string;
        readonly currentValue: string;
        readonly adjustment: string;
        readonly calculation: string;
        readonly riskCharge: string;
        readonly minimumAdjustment: string;
        readonly difference: string;
        readonly bothMinimum: string;
        readonly adjustmentHint: string;
        readonly currentPremium: string;
        readonly newPremium: string;
        readonly remaining: string;
        readonly days: string;
        readonly remainingSpan: string;
        readonly termSpan: string;
        readonly net: string;
        readonly prorated: string;
        readonly confirm: string;
        readonly abort: string;
        readonly cancelDate: string;
        readonly range: string;
        readonly client: string;
        readonly sale: string;
        readonly closure: string;
        readonly other: string;
        readonly notes: string;
        readonly refund: string;
        readonly refundHint: string;
        readonly coverage: string;
        readonly final: string;
        readonly notice: string;
        readonly back: string;
        readonly loading: string;
        readonly prompt: string;
      };
      readonly operations: {
        readonly viewPolicy: string;
        readonly viewMovements: string;
        readonly refund: string;
        readonly confirmWithdrawal: string;
        readonly restored: string;
        readonly movementId: string;
        readonly related: string;
        readonly cancelId: string;
        readonly actor: string;
        readonly aggregate: string;

        readonly heading: string;
        readonly hint: string;
        readonly closed: string;
        readonly tabs: {
          readonly endorse: string;
          readonly cancel: string;
          readonly withdraw: string;
        };
        readonly hints: {
          readonly endorse: string;
          readonly cancel: string;
          readonly withdraw: string;
        };
        readonly submit: {
          readonly endorse: string;
          readonly cancel: string;
          readonly withdraw: string;
        };
        readonly insuredValue: string;
        readonly current: string;
        readonly effectiveDate: string;
        readonly dateRange: string;
        readonly scheduled: string;
        readonly done: {
          readonly endorse: string;
          readonly cancel: string;
          readonly withdraw: string;
        };
        readonly impact: string;
        readonly updating: string;
        readonly codes: {
          readonly INVALID_EFFECTIVE_DATE: string;
          readonly INSURED_VALUE_UNCHANGED: string;
          readonly INVALID_INSURED_VALUE: string;
          readonly POLICY_NOT_ACTIVE: string;
          readonly CANCELLATION_ALREADY_SCHEDULED: string;
          readonly CANCELLATION_NOT_SCHEDULED: string;
          readonly CANCELLATION_ALREADY_EFFECTIVE: string;
          readonly CONCURRENT_MODIFICATION: string;
        };
        readonly movements: {
          readonly heading: string;
          readonly hint: string;
          readonly date: string;
          readonly type: string;
          readonly amount: string;
          readonly version: string;
          readonly reason: string;
          readonly recorded: string;
          readonly empty: string;
          readonly failed: string;
          readonly types: Record<PremiumMovementType, string>;
        };
      };
    };
    readonly createUser: {
      readonly title: string;
      readonly heading: string;
      readonly intro: string;
      readonly details: {
        readonly heading: string;
        readonly intro: string;
        readonly firstName: string;
        readonly lastName: string;
        readonly username: string;
        readonly usernameHint: string;
        readonly email: string;
        readonly emailPlaceholder: string;
        readonly emailHint: string;
        readonly idType: string;
        readonly idTypes: Record<DocumentType, string>;
        readonly idNumber: string;
        readonly idNumberHint: string;
      };
      readonly roles: {
        readonly heading: string;
        readonly intro: string;
        readonly effective: string;
        readonly unavailable: string;
        readonly retry: string;
        readonly names: Record<Role, { readonly name: string; readonly description: string }>;
      };
      readonly groups: {
        readonly quotes: string;
        readonly policies: string;
        readonly risk: string;
        readonly administration: string;
        readonly security: string;
        readonly audit: string;
      };
      readonly permissions: {
        readonly QUOTE_READ: string;
        readonly QUOTE_CREATE: string;
        readonly POLICY_ISSUE: string;
        readonly POLICY_READ: string;
        readonly POLICY_ENDORSE: string;
        readonly POLICY_CANCEL: string;
        readonly POLICY_WITHDRAW_CANCELLATION: string;
        readonly QUOTE_APPROVE: string;
        readonly QUOTE_REJECT: string;
        readonly USER_CREATE: string;
        readonly USER_READ: string;
        readonly USER_UPDATE: string;
        readonly USER_ACTIVATE: string;
        readonly USER_DEACTIVATE: string;
        readonly ROLE_ASSIGN: string;
        readonly ROLE_REVOKE: string;
        readonly CREDENTIALS_CREATE: string;
        readonly PASSWORD_CHANGE: string;
        readonly CREDENTIALS_UNLOCK: string;
        readonly SESSION_REVOKE: string;
        readonly AUDIT_READ: string;
        readonly OUTBOX_READ: string;
        readonly OUTBOX_REPLAY: string;
        readonly PROJECTION_ADMINISTER: string;
      };
      readonly summary: {
        readonly heading: string;
        readonly intro: string;
        readonly user: string;
        readonly newUser: string;
        readonly role: string;
        readonly noRole: string;
        readonly permissions: string;
        readonly password: string;
        readonly initialPassword: string;
        readonly create: string;
        readonly creating: string;
      };
      readonly errors: {
        readonly required: string;
        readonly invalid: string;
        readonly conflict: string;
        readonly permissions: string;
        readonly unconfirmed: string;
      };
      readonly created: {
        readonly heading: string;
        readonly body: string;
        readonly expired: string;
        readonly another: string;
        readonly home: string;
      };
    };
    readonly markets: {
      readonly title: string;
      readonly heading: string;
      readonly intro: string;
      readonly retry: string;
      readonly newMarket: string;
      readonly currency: {
        readonly inForce: string;
        readonly none: string;
        readonly period: string;
        readonly openEnded: string;
        readonly next: string;
      };
      readonly fields: {
        readonly marketId: string;
        readonly currency: string;
        readonly minimumInsuredValue: string;
        readonly maximumInsuredValue: string;
        readonly minimumPremium: string;
        readonly riskLoadingThreshold: string;
        readonly riskLoadingFactor: string;
        readonly manualReviewThreshold: string;
        readonly rates: string;
      };
      readonly versions: {
        readonly heading: string;
        readonly version: string;
        readonly created: string;
        readonly initial: string;
        readonly copy: string;
        readonly enable: string;
      };
      readonly periods: {
        readonly heading: string;
        readonly version: string;
        readonly from: string;
        readonly to: string;
        readonly status: string;
        readonly statuses: Record<MarketPeriodStatus, string>;
        readonly empty: string;
        readonly end: string;
        readonly cancel: string;
        readonly confirmCancel: string;
      };
      readonly versionForm: {
        readonly heading: string;
        readonly newHeading: string;
        readonly intro: string;
        readonly marketIdHint: string;
        readonly factorHint: string;
        readonly ratesHint: string;
        readonly submit: string;
        readonly submitting: string;
      };
      readonly enableForm: {
        readonly heading: string;
        readonly intro: string;
        readonly from: string;
        readonly fromHint: string;
        readonly to: string;
        readonly toHint: string;
        readonly replace: string;
        readonly submit: string;
        readonly submitting: string;
      };
      readonly endForm: {
        readonly heading: string;
        readonly at: string;
        readonly atHint: string;
        readonly submit: string;
        readonly submitting: string;
      };
      readonly done: {
        readonly created: string;
        readonly enabled: string;
        readonly ended: string;
        readonly cancelled: string;
      };
      readonly errors: {
        readonly required: string;
        readonly invalid: string;
        readonly overlap: string;
        readonly notChangeable: string;
        readonly notFound: string;
        readonly permissions: string;
        readonly unconfirmed: string;
      };
    };
  };
}
