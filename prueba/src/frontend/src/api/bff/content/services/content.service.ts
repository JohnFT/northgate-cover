import type { BackendName } from '@shared/contracts/session.contract';
import {
  isLocale,
  PAGE_PERMISSIONS,
  type Catalog,
  type Locale,
  type PageContent,
  type PageId,
} from '@shared/contracts/content.contract';
import { en } from '../catalogs/en';
import { es } from '../catalogs/es';

const CATALOGS: Record<Locale, Catalog> = { es, en };

/** Intl formatting per language; dates come from the backend in UTC. */
const INTL_LOCALES: Record<Locale, string> = { es: 'es-ES', en: 'en-GB' };

export interface ContentSettings {
  /** Language when neither the request nor the browser chooses one we serve. */
  readonly defaultLocale: Locale;
  /** Currency of new quotations: the backend market's. */
  readonly currency: string;
  /** Backends a sign-in can choose, the default first. */
  readonly backends?: readonly BackendName[];
}

/**
 * Everything a page shows that is not business data: its texts in the user's
 * language, how to format money and dates, and what the user's permissions
 * let it offer. Catalogs live in this module (catalogs/*.ts).
 */
export class ContentService {
  constructor(private readonly settings: ContentSettings) {}

  /**
   * The language for a request: the one asked for (query or cookie) when
   * served, else the best of Accept-Language, else the default.
   */
  resolveLocale(requested: string | undefined, acceptLanguage: string | undefined): Locale {
    if (isLocale(requested)) return requested;
    return bestOf(acceptLanguage) ?? this.settings.defaultLocale;
  }

  pageContent<P extends PageId>(
    page: P,
    locale: Locale,
    userPermissions: readonly string[],
  ): PageContent<P> {
    const catalog = CATALOGS[locale];
    const granted = new Set(userPermissions);
    const rules: Record<string, readonly string[]> = PAGE_PERMISSIONS[page];
    const permissions = Object.fromEntries(
      Object.entries(rules).map(([name, required]) => [
        name,
        required.every((permission) => granted.has(permission)),
      ]),
    ) as PageContent<P>['permissions'];
    return {
      page,
      locale,
      texts: catalog.pages[page] as PageContent<P>['texts'],
      common: catalog.common,
      format: { locale: INTL_LOCALES[locale], currency: this.settings.currency, timeZone: 'UTC' },
      permissions,
      backends: this.settings.backends ?? ['current'],
    };
  }
}

/** The served language with the highest q in an Accept-Language header. */
function bestOf(header: string | undefined): Locale | undefined {
  if (!header) return undefined;
  return header
    .split(',')
    .map((part, index) => {
      const [tag = '', ...params] = part.trim().split(';');
      const q = Number(
        params
          .find((p) => p.trim().startsWith('q='))
          ?.trim()
          .slice(2) ?? 1,
      );
      return { language: tag.toLowerCase().split('-')[0], q: Number.isNaN(q) ? 0 : q, index };
    })
    .filter((entry) => entry.q > 0 && isLocale(entry.language))
    .sort((a, b) => b.q - a.q || a.index - b.index)
    .map((entry) => entry.language as Locale)[0];
}
