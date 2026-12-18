import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { provideTestContent, settle } from '../../core/content/content.testing';
import { RecoveryPage } from './recovery-page';

describe('Forgot password page', () => {
  it('validates, handles an unavailable BFF and retries', async () => {
    TestBed.configureTestingModule({
      providers: [
        provideRouter([{ path: 'forgot-password', component: RecoveryPage }]),
        provideHttpClient(),
        provideHttpClientTesting(),
        provideTestContent(),
      ],
    });
    const http = TestBed.inject(HttpTestingController);
    const harness = await RouterTestingHarness.create('/forgot-password');
    await settle(harness);
    const page = harness.routeNativeElement!;
    expect(page.querySelector('label .text-destructive')?.textContent).toBe('*');
    const form = page.querySelector('form')!;
    const submit = () => form.dispatchEvent(new Event('submit', { cancelable: true }));
    const fill = (value: string) => {
      const input = page.querySelector<HTMLInputElement>('[formControlName="login"]')!;
      input.value = value;
      input.dispatchEvent(new Event('input'));
    };
    fill('  ');
    submit();
    http.verify();
    fill(' ada@northgate.test ');
    submit();
    submit();
    const url = '/api/auth/forgot-password';
    const request = http.expectOne({ method: 'POST', url });
    expect(request.request.body).toEqual({ login: 'ada@northgate.test' });
    request.flush({}, { status: 503, statusText: 'Service Unavailable' });
    await Promise.resolve();
    harness.detectChanges();
    expect(page.querySelector('[role=alert]')?.textContent).toContain('unavailable');
    expect(page.querySelector('[role=status]')).toBeNull();
    submit();
    http.expectOne(url).flush(null, { status: 202, statusText: 'Accepted' });
    await Promise.resolve();
    harness.detectChanges();
    expect(page.querySelector('[role=status]')?.textContent).toContain('temporary password');
    expect(page.querySelector('form')).toBeNull();
    http.verify();
  });
});
