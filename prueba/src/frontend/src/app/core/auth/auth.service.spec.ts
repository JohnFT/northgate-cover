import { provideHttpClient, withXsrfConfiguration } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { AuthService } from './auth.service';

const SESSION = {
  user: {
    userId: '11111111-1111-4111-8111-111111111111',
    username: 'admin',
    email: 'ada@northgate.test',
    firstName: 'Ada',
    lastName: 'Admin',
    fullName: 'Ada Admin',
    roles: ['ADMIN'],
    permissions: ['QUOTE_READ'],
    passwordChangeRequired: false,
  },
  sessionExpiresAt: new Date().toISOString(),
};

const tick = () => new Promise((resolve) => setTimeout(resolve));

describe('AuthService', () => {
  let http: HttpTestingController;
  let auth: AuthService;

  beforeEach(() => {
    document.cookie = 'XSRF-TOKEN=server-issued-token; path=/';
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(
          withXsrfConfiguration({ cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN' }),
        ),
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

  it('fetches the CSRF cookie once when the app starts', async () => {
    const started = auth.initialize();

    http.expectOne('/api/auth/csrf').flush(null, { status: 204, statusText: 'No Content' });
    await tick();
    http.expectOne('/api/auth/session').flush(null, { status: 401, statusText: 'Unauthorized' });
    await started;

    expect(auth.user()).toBeNull();
  });

  it('logs in with one request that returns the session and sends the CSRF header', async () => {
    const login = auth.login('admin', 'secret');

    const post = http.expectOne('/api/auth/login');
    expect(post.request.headers.get('X-XSRF-TOKEN')).toBe('server-issued-token');
    post.flush(SESSION);
    await login;

    expect(auth.user()?.fullName).toBe('Ada Admin');
    http.expectNone('/api/auth/csrf');
    http.expectNone('/api/auth/session');
  });

  it('logs out with one request', async () => {
    const logout = auth.logout();

    const post = http.expectOne('/api/auth/logout');
    expect(post.request.headers.get('X-XSRF-TOKEN')).toBe('server-issued-token');
    post.flush(null, { status: 204, statusText: 'No Content' });
    await logout;

    expect(auth.user()).toBeNull();
  });
});
