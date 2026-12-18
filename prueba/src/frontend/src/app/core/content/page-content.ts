import { isPlatformServer } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import {
  InjectionToken,
  PLATFORM_ID,
  REQUEST_CONTEXT,
  effect,
  inject,
  type Signal,
} from '@angular/core';
import { Title } from '@angular/platform-browser';
import { injectQuery, keepPreviousData } from '@tanstack/angular-query';
import { firstValueFrom } from 'rxjs';

import type { Locale, PageContent, PageId, PageTexts } from '@shared/contracts/content.contract';
import { AuthService } from '../auth/auth.service';
import type { SsrRequestContext } from '../auth/ssr-request-context';
import { LocaleService } from './locale.service';

export type ContentSource = <P extends PageId>(page: P, locale: Locale) => Promise<PageContent<P>>;

/**
 * Where page content comes from: in the server render, straight from the BFF
 * (no HTTP); in the browser, GET /api/content/pages/:page.
 */
export const CONTENT_SOURCE = new InjectionToken<ContentSource>('CONTENT_SOURCE', {
  providedIn: 'root',
  factory: () => {
    const context = inject(REQUEST_CONTEXT, { optional: true }) as SsrRequestContext | null;
    if (isPlatformServer(inject(PLATFORM_ID)) && context?.content) {
      return context.content;
    }
    const http = inject(HttpClient);
    return <P extends PageId>(page: P, locale: Locale) =>
      firstValueFrom(
        http.get<PageContent<P>>(`/api/content/pages/${page}`, { params: { locale } }),
      );
  },
});

/**
 * The texts, formats and permissions of a page (TanStack Query). The server
 * render waits for it and hands the result to the browser, which does not
 * ask again. Keyed by language and user: permissions are the user's own.
 * While another language loads, the previous texts stay on screen.
 *
 * @param title the browser tab title, from the page texts
 */
export function injectPageContent<P extends PageId>(
  page: P,
  title?: (texts: PageTexts<P>) => string,
): Signal<PageContent<P> | undefined> {
  const source = inject(CONTENT_SOURCE);
  const locale = inject(LocaleService).locale;
  const auth = inject(AuthService);
  const query = injectQuery(() => ({
    queryKey: ['page-content', page, locale(), auth.user()?.userId ?? null] as const,
    queryFn: ({ queryKey }: { queryKey: readonly [string, P, Locale, string | null] }) =>
      source(page, queryKey[2]),
    staleTime: Infinity,
    placeholderData: keepPreviousData,
  }));
  if (title) {
    const tab = inject(Title);
    effect(() => {
      const content = query.data();
      if (content) tab.setTitle(title(content.texts));
    });
  }
  return query.data;
}
