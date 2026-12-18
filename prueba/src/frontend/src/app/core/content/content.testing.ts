import {
  inject,
  provideEnvironmentInitializer,
  type EnvironmentProviders,
  type Provider,
} from '@angular/core';
import { provideTanStackQuery, QueryClient } from '@tanstack/angular-query';

import { PAGE_PERMISSIONS, type Locale, type PageId } from '@shared/contracts/content.contract';
import { ContentService } from '../../../api/bff/content/services/content.service';
import { AuthService } from '../auth/auth.service';
import { CONTENT_SOURCE } from './page-content';
import { LocaleService } from './locale.service';

const ALL_PERMISSIONS = [
  ...new Set(
    Object.values(PAGE_PERMISSIONS).flatMap((rules) =>
      Object.values(rules as Record<string, readonly string[]>).flat(),
    ),
  ),
];

/**
 * For specs: page content from the real BFF catalogs, without HTTP, for the
 * permissions the (possibly fake) AuthService grants.
 */
export function provideTestContent(locale: Locale = 'en'): (Provider | EnvironmentProviders)[] {
  const service = new ContentService({ defaultLocale: locale, currency: 'EUR' });
  return [
    provideTanStackQuery(
      () => new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: Infinity } } }),
    ),
    {
      provide: CONTENT_SOURCE,
      useFactory: () => {
        const auth = inject(AuthService);
        return <P extends PageId>(page: P, requested: Locale) =>
          Promise.resolve(
            service.pageContent(
              page,
              requested,
              ALL_PERMISSIONS.filter((permission) => auth.hasPermission(permission)),
            ),
          );
      },
    },
    provideEnvironmentInitializer(() => {
      const locales = inject(LocaleService);
      if (locales.locale() !== locale) locales.set(locale);
    }),
  ];
}

/**
 * For specs: lets the page content resolve and renders the result. Content
 * comes asynchronously (TanStack Query), even from the fake source above.
 */
export async function settle(fixture: { detectChanges(): void }): Promise<void> {
  for (let tick = 0; tick < 5; tick++) {
    await new Promise((resolve) => setTimeout(resolve));
    fixture.detectChanges();
  }
}
