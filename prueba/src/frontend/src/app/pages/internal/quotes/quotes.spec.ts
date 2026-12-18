import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting, HttpTestingController } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { routes } from '../../../app.routes';
import { AuthService } from '../../../core/auth/auth.service';
import { provideTestContent, settle } from '../../../core/content/content.testing';

for (const path of ['/quotes', '/risk-review', '/risk-review?view=history']) {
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
    const history = path.includes('history');
    expect(first.request.params.getAll('reviewStatus')).toEqual(
      history ? ['APPROVED', 'REJECTED'] : path === '/risk-review' ? ['PENDING'] : null,
    );
    expect(first.request.params.get('status')).toBe(path === '/risk-review' ? 'OPEN' : null);
    const content = history
      ? ['APPROVED', 'REJECTED'].map((reviewStatus, i) => ({
          quoteId: String(i),
          businessName: 'Shop',
          businessType: 'WORKSHOP',
          reviewStatus,
          status: i ? 'EXPIRED' : 'ISSUED',
          reviewedAt: '2026-10-10T14:00:00Z',
          reviewedByName: 'Ana García',
          reviewReason: i ? 'Riesgo de incendio alto' : 'Aprobada con inspección',
          insuredValue: { amount: 50000, currency: 'EUR' },
          annualPremium: { amount: 500, currency: 'EUR' },
        }))
      : [];
    first.flush({ content, page: 0, totalPages: 2, totalElements: 11 });
    harness.detectChanges();
    if (history) {
      expect(page.querySelector('a[aria-current=page]')?.textContent).toContain('History');
      expect(page.querySelector('[data-state=APPROVED]')?.textContent).toContain('Approved');
      expect(page.querySelector('[data-state=REJECTED]')?.textContent).toContain('Rejected');
      expect(page.querySelector('a[href="/quotes/0"]')).toBeTruthy();
      expect(page.querySelector('tbody')?.textContent).toContain('Issued');
      expect(page.querySelector('tbody')?.textContent).toContain('Ana García');
      expect(page.querySelector('td[title="Riesgo de incendio alto"]')).toBeTruthy();
    }
    page.querySelector<HTMLButtonElement>('footer button:last-child')!.click();
    const next = request();
    expect(next.request.params.get('page')).toBe('1');
    next.flush(null, { status: 503, statusText: 'Unavailable' });
    harness.detectChanges();
    expect(page.querySelector('[role=alert]')?.textContent).toContain('Retry');
    if (path === '/risk-review') {
      await harness.navigateByUrl('/risk-review?view=history');
      const switched = request();
      expect(switched.request.params.has('status')).toBe(false);
      expect(switched.request.params.get('page')).toBe('0');
      switched.flush({ content: [], page: 0, totalPages: 0, totalElements: 0 });
      harness.detectChanges();
      expect(page.textContent).toContain('No reviewed quotations');
    }
    http.verify();
  });
}
