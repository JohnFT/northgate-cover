import { DOCUMENT, Injectable, REQUEST_CONTEXT, inject, signal } from '@angular/core';

import { LOCALES, LOCALE_COOKIE, isLocale, type Locale } from '@shared/contracts/content.contract';
import type { SsrRequestContext } from '../auth/ssr-request-context';

/**
 * The page language. The server render takes it from the BFF (cookie, then
 * Accept-Language) and writes it to <html lang>; the browser reads it back
 * from there, so both render the same texts.
 */
@Injectable({ providedIn: 'root' })
export class LocaleService {
  private readonly document = inject(DOCUMENT);
  private readonly context = inject(REQUEST_CONTEXT, {
    optional: true,
  }) as SsrRequestContext | null;

  private readonly current = signal<Locale>(this.initial());
  readonly locale = this.current.asReadonly();

  /** Remembered for a year; pages refetch their content in the new language. */
  set(locale: Locale): void {
    this.document.cookie = `${LOCALE_COOKIE}=${locale}; Path=/; Max-Age=31536000; SameSite=Lax`;
    this.document.documentElement.lang = locale;
    this.current.set(locale);
  }

  private initial(): Locale {
    const requested = this.context?.locale ?? this.document.documentElement.lang;
    const locale = isLocale(requested) ? requested : LOCALES[0];
    this.document.documentElement.lang = locale;
    return locale;
  }
}
