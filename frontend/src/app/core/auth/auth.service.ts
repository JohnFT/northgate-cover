import { isPlatformServer } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import {
  Injectable,
  PLATFORM_ID,
  REQUEST_CONTEXT,
  TransferState,
  computed,
  inject,
  makeStateKey,
  signal,
} from '@angular/core';
import { firstValueFrom } from 'rxjs';

import type { CurrentUser, SessionView } from '@shared/contracts/session.contract';
import { SsrRequestContext } from './ssr-request-context';

const SESSION_USER = makeStateKey<CurrentUser | null>('northgate.session.user');

/**
 * The signed-in user, for UI decisions only: the backend authorizes every
 * call. Tokens never reach the browser (ADR 0005); the session lives in an
 * HttpOnly cookie between the browser and the BFF.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  private readonly platformId = inject(PLATFORM_ID);
  private readonly transferState = inject(TransferState);
  private readonly requestContext = inject(REQUEST_CONTEXT, {
    optional: true,
  }) as SsrRequestContext | null;

  private readonly currentUser = signal<CurrentUser | null>(null);

  readonly user = this.currentUser.asReadonly();
  readonly isAuthenticated = computed(() => this.currentUser() !== null);

  hasPermission(permission: string): boolean {
    return this.currentUser()?.permissions.includes(permission) ?? false;
  }

  /**
   * Runs once when the app starts.
   * - Server: the user comes from the request (the BFF session cookie).
   * - Browser: fetches the CSRF cookie once (GET /api/auth/csrf); the user
   *   comes from the server render (TransferState), or from GET
   *   /api/auth/session when the page was not server-rendered.
   */
  async initialize(): Promise<void> {
    if (isPlatformServer(this.platformId)) {
      const user = this.requestContext?.user ?? null;
      this.currentUser.set(user);
      this.transferState.set(SESSION_USER, user);
      return;
    }
    const csrf = firstValueFrom(this.http.get('/api/auth/csrf'));
    if (this.transferState.hasKey(SESSION_USER)) {
      this.currentUser.set(this.transferState.get(SESSION_USER, null));
      this.transferState.remove(SESSION_USER);
    } else {
      await this.reload();
    }
    await csrf.catch(() => undefined); // the server render also sets the cookie
  }

  async reload(): Promise<void> {
    try {
      const view = await firstValueFrom(this.http.get<SessionView>('/api/auth/session'));
      this.currentUser.set(view.user);
    } catch {
      this.currentUser.set(null);
    }
  }

  /**
   * Returns the session directly; no further call is needed. The response
   * also renews the CSRF cookie for the new session.
   * Rejects with the HttpErrorResponse (401, 429, 503...) on failure.
   */
  async login(username: string, password: string): Promise<void> {
    const view = await firstValueFrom(
      this.http.post<SessionView>('/api/auth/login', { username, password }),
    );
    this.currentUser.set(view.user);
  }

  /** The response renews the CSRF cookie for the signed-out state. */
  async logout(): Promise<void> {
    try {
      await firstValueFrom(this.http.post('/api/auth/logout', null));
    } finally {
      this.currentUser.set(null);
    }
  }
}
