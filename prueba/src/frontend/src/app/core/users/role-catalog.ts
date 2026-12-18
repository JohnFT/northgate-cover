import { isPlatformServer } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import { InjectionToken, PLATFORM_ID, REQUEST_CONTEXT, inject } from '@angular/core';
import { injectQuery } from '@tanstack/angular-query';
import { firstValueFrom } from 'rxjs';

import type { RoleView } from '@shared/contracts/user.contract';
import { AuthService } from '../auth/auth.service';
import type { SsrRequestContext } from '../auth/ssr-request-context';

export type RoleSource = () => Promise<readonly RoleView[]>;

/**
 * Where the role catalog comes from: in the server render, straight from the
 * BFF (no HTTP); in the browser, GET /api/users/roles.
 */
export const ROLE_SOURCE = new InjectionToken<RoleSource>('ROLE_SOURCE', {
  providedIn: 'root',
  factory: () => {
    const context = inject(REQUEST_CONTEXT, { optional: true }) as SsrRequestContext | null;
    if (isPlatformServer(inject(PLATFORM_ID)) && context?.roles) {
      return context.roles;
    }
    const http = inject(HttpClient);
    return () => firstValueFrom(http.get<readonly RoleView[]>('/api/users/roles'));
  },
});

/**
 * The roles and their permissions (TanStack Query). Rendered on the server and
 * handed to the browser; roles change only with a backend release.
 */
export function injectRoleCatalog() {
  const source = inject(ROLE_SOURCE);
  const auth = inject(AuthService);
  return injectQuery(() => ({
    queryKey: ['roles', auth.user()?.userId ?? null] as const,
    queryFn: () => source(),
    staleTime: Infinity,
  }));
}
