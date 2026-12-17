import { provideHttpClient, withXsrfConfiguration } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { AuthService } from './auth.service';

describe('AuthService CSRF', () => {
  let http: HttpTestingController;
  let auth: AuthService;

  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=server-issued-token; path=/';
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' })),
        provideHttpClientTesting(),
      ],
    });
    http = TestBed.inject(HttpTestingController);
    auth = TestBed.inject(AuthService);
  });

  afterEach(() => {
    http.verify();
    document.cookie = 'XSRF-TOKEN=; path=/; max-age=0';
  });

  it('sends the server-issued token on mutations and not on GET', async () => {
    const login = auth.login('admin', 'secret');

    const csrf = http.expectOne('/api/auth/csrf');
    expect(csrf.request.headers.has('X-XSRF-TOKEN')).toBe(false);
    csrf.flush(null, { status: 204, statusText: 'No Content' });
    await new Promise((resolve) => setTimeout(resolve));

    const post = http.expectOne('/api/auth/login');
    expect(post.request.headers.get('X-XSRF-TOKEN')).toBe('server-issued-token');
    post.flush({ user: { fullName: 'Ada' }, sessionExpiresAt: new Date().toISOString() });
    await login;
  });
});
