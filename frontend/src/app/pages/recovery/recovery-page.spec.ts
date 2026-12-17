import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { RouterTestingHarness } from '@angular/router/testing';
import { RecoveryPage } from './recovery-page';

describe('Recovery pages', () => {
  for (const path of ['forgot-password', 'recover-username']) {
    it('validates, handles unavailable BFF and retries ' + path, async () => {
      TestBed.configureTestingModule({
        providers: [
          provideRouter([{ path, component: RecoveryPage }]),
          provideHttpClient(),
          provideHttpClientTesting(),
        ],
      });
      const http = TestBed.inject(HttpTestingController);
      const harness = await RouterTestingHarness.create('/' + path);
      const page = harness.routeNativeElement!;
      const form = page.querySelector('form')!;
      const submit = () => form.dispatchEvent(new Event('submit', { cancelable: true }));
      const fill = (field: string, value: string) => {
        const input = page.querySelector<HTMLInputElement>('[formControlName="' + field + '"]')!;
        input.value = value;
        input.dispatchEvent(new Event('input'));
      };
      fill('username', '  ');
      submit();
      http.verify();
      fill('username', ' ada ');
      const account = path === 'recover-username';
      if (account) {
        submit();
        http.verify();
        fill('documentNumber', ' 001-A ');
      }
      submit();
      submit();
      const url = '/api/auth/' + path;
      const request = http.expectOne({ method: 'POST', url });
      expect(request.request.body).toEqual(
        account ? { username: 'ada', documentNumber: '001-A' } : { username: 'ada' },
      );
      request.flush({}, { status: 404, statusText: 'Not Found' });
      await Promise.resolve();
      harness.detectChanges();
      expect(page.querySelector('[role=alert]')?.textContent).toContain('unavailable');
      expect(page.querySelector('[role=status]')).toBeNull();
      submit();
      http.expectOne(url).flush(null, { status: 202, statusText: 'Accepted' });
      await Promise.resolve();
      harness.detectChanges();
      expect(page.querySelector('[role=status]')?.textContent).toContain('registered email');
      expect(page.querySelector('form')).toBeNull();
      http.verify();
    });
  }
});
