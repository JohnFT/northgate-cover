import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';

import type { SessionView } from '@shared/contracts/session.contract';
import { routes } from '../../app.routes';
import { AuthService } from '../../core/auth/auth.service';
import { provideTestContent, settle } from '../../core/content/content.testing';

const tick = () => new Promise((resolve) => setTimeout(resolve));

function session(passwordChangeRequired: boolean): SessionView {
  return {
    user: {
      backend: 'current',
      userId: '11111111-1111-4111-8111-111111111111',
      username: 'ada',
      email: 'ada@northgate.test',
      firstName: 'Ada',
      lastName: 'Admin',
      fullName: 'Ada Admin',
      roles: ['AGENT'],
      permissions: [],
      passwordChangeRequired,
    },
    sessionExpiresAt: new Date(Date.now() + 3_600_000).toISOString(),
  };
}

describe('Change password page', () => {
  let http: HttpTestingController;

  async function signIn(passwordChangeRequired: boolean) {
    TestBed.configureTestingModule({
      providers: [
        provideRouter(routes),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideTestContent(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    const login = TestBed.inject(AuthService).login('ada', 'secret');
    http.expectOne('/api/auth/login').flush(session(passwordChangeRequired));
    await login;
  }

  afterEach(() => http.verify());

  it('keeps a user with a temporary password on /change-password', async () => {
    await signIn(true);

    const harness = await RouterTestingHarness.create('/quotes');
    await settle(harness);

    expect(TestBed.inject(Router).url).toBe('/change-password');
    expect(harness.routeNativeElement?.textContent).toContain('Temporary password');
  });

  it('lets other users reach the workspace and change their password when they want', async () => {
    await signIn(false);

    const harness = await RouterTestingHarness.create('/change-password');
    await settle(harness);

    expect(TestBed.inject(Router).url).toBe('/change-password');
    expect(harness.routeNativeElement?.textContent).toContain('Current password');
  });

  it('validates, shows backend errors and signs in again after the change', async () => {
    await signIn(true);
    const harness = await RouterTestingHarness.create('/change-password');
    await settle(harness);
    const page = harness.routeNativeElement!;
    expect(page.querySelector('label .text-destructive')?.textContent).toBe('*');
    const fill = (field: string, value: string) => {
      const input = page.querySelector<HTMLInputElement>(`[formControlName="${field}"]`)!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    };
    const submit = async () => {
      page.querySelector('form')!.dispatchEvent(new Event('submit', { cancelable: true }));
      await tick();
      harness.detectChanges();
    };

    fill('currentPassword', 'temporary-password-123');
    fill('newPassword', 'short');
    fill('confirmPassword', 'short');
    await submit();
    expect(page.querySelector('[role=alert]')?.textContent).toContain('at least 8');

    fill('newPassword', 'a-brand-new-password');
    fill('confirmPassword', 'a-different-password');
    await submit();
    expect(page.querySelector('[role=alert]')?.textContent).toContain('do not match');

    fill('confirmPassword', 'a-brand-new-password');
    await submit();
    const rejected = http.expectOne({ method: 'POST', url: '/api/auth/change-password' });
    expect(rejected.request.body).toEqual({
      currentPassword: 'temporary-password-123',
      newPassword: 'a-brand-new-password',
    });
    rejected.flush(
      { status: 400, code: 'INVALID_PASSWORD' },
      { status: 400, statusText: 'Bad Request' },
    );
    await tick();
    harness.detectChanges();
    expect(page.querySelector('[role=alert]')?.textContent).toContain('not correct');

    fill('currentPassword', 'temporary-password-123');
    await submit();
    http
      .expectOne('/api/auth/change-password')
      .flush(null, { status: 204, statusText: 'No Content' });
    const router = TestBed.inject(Router);
    await vi.waitFor(() => expect(router.url).toBe('/login?passwordChanged=1'), { timeout: 2000 });
    await settle(harness);

    expect(TestBed.inject(AuthService).isAuthenticated()).toBe(false);
    expect(harness.routeNativeElement?.textContent).toContain('Your password was changed');
  });
});
