import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from '../../../app.routes';
import { AuthService } from '../../../core/auth/auth.service';
import { provideTestContent, settle } from '../../../core/content/content.testing';

async function workspace(permissions: string[]) {
  const user = { firstName: 'Ada', fullName: 'Ada Test', roles: ['AGENT'] };
  TestBed.configureTestingModule({
    providers: [
      provideHttpClient(),
      provideHttpClientTesting(),
      provideRouter(routes),
      provideTestContent(),
      {
        provide: AuthService,
        useValue: {
          user: () => user,
          isAuthenticated: () => true,
          passwordChangeRequired: () => false,
          hasPermission: (p: string) => permissions.includes(p),
        },
      },
    ],
  });
  const harness = await RouterTestingHarness.create('/');
  await settle(harness);
  return {
    harness,
    root: harness.routeNativeElement!,
    http: TestBed.inject(HttpTestingController),
  };
}
it('uses full filtered totals, independent retries and scoped links', async () => {
  const { harness, root, http } = await workspace([
    'QUOTE_READ',
    'POLICY_READ',
    'QUOTE_CREATE',
    'POLICY_ISSUE',
  ]);
  expect(root.textContent).toContain('Welcome, Ada');
  expect(root.querySelector('.skeleton')).not.toBeNull();
  const requests = http.match(() => true);
  expect(requests.length).toBe(10);
  for (const request of requests) {
    const params = request.request.params;
    if (params.get('status') === 'ACTIVE')
      request.flush(null, { status: 503, statusText: 'Offline' });
    else {
      if (params.get('reviewStatus') === 'PENDING') expect(params.get('status')).toBe('OPEN');
      request.flush({
        totalElements: params.get('reviewStatus') === 'PENDING' ? 47 : 0,
        content: [],
      });
    }
  }
  harness.detectChanges();
  expect(root.querySelectorAll('[data-card] strong').length).toBe(3);
  expect(root.querySelector('[data-card]')?.parentElement?.textContent).toContain('47');
  expect(root.querySelector('a[href="/quotes?status=OPEN&reviewStatus=PENDING"]')).not.toBeNull();
  expect(root.querySelector('a[href="/quotes?readyToIssue=true"]')).not.toBeNull();
  root.querySelector<HTMLButtonElement>('[data-card] button')!.click();
  http
    .expectOne((r) => r.url === '/api/policies' && r.params.get('status') === 'ACTIVE')
    .flush({ totalElements: 113, content: [] });
  harness.detectChanges();
  expect(root.querySelector('[data-card] strong')?.textContent).toBe('113');
  http.verify();
});
it('does not fetch or offer unauthorized actions', async () => {
  const { root, http } = await workspace(['POLICY_READ']);
  expect(root.textContent).not.toContain('New quotation');
  expect(root.textContent).not.toContain('Ready to issue');
  expect(http.match('/api/quotes').length).toBe(0);
  expect(http.match((r) => r.url === '/api/policies').length).toBe(3);
  http.verify();
});
it('overrides the system theme and remembers it', async () => {
  document.cookie = 'ng-theme=light; Path=/';
  try {
    const { root, harness } = await workspace([]);
    const button = root.querySelector<HTMLButtonElement>('[aria-label*="themes"]')!;
    for (const theme of ['dark', 'light']) {
      button.click();
      harness.detectChanges();
      expect(root.querySelector('[data-theme]')?.getAttribute('data-theme')).toBe(theme);
      expect(document.cookie).toContain('ng-theme=' + theme);
    }
  } finally {
    document.cookie = 'ng-theme=; Max-Age=0; Path=/';
  }
});
