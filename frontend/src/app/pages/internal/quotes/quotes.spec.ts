import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from '../../../app.routes';
import { AuthService } from '../../../core/auth/auth.service';
import { provideTestContent, settle } from '../../../core/content/content.testing';

for (const path of ['/quotes', '/risk-review']) {
  it('queries and paginates ' + path, async () => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(),
        provideHttpClientTesting(),
        provideRouter(routes),
        provideTestContent(),
        {
          provide: AuthService,
          useValue: {
            user: () => ({ fullName: 'Test', roles: [] }),
            isAuthenticated: () => true,
            passwordChangeRequired: () => false,
            hasPermission: (p: string) => p === 'QUOTE_READ',
          },
        },
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const harness = await RouterTestingHarness.create(path);
    await settle(harness);
    const page = harness.routeNativeElement!;
    const request = () => http.expectOne((r) => r.url === '/api/quotes' && r.method === 'GET');
    const first = request();
    expect(first.request.params.get('reviewStatus')).toBe(
      path === '/risk-review' ? 'PENDING' : null,
    );
    first.flush({ content: [], page: 0, totalPages: 2, totalElements: 11 });
    harness.detectChanges();
    page.querySelector<HTMLButtonElement>('footer button:last-child')!.click();
    const next = request();
    expect(next.request.params.get('page')).toBe('1');
    next.flush(null, { status: 503, statusText: 'Unavailable' });
    harness.detectChanges();
    expect(page.querySelector('[role=alert]')?.textContent).toContain('Retry');
    http.verify();
  });
}
