import { HttpClient, setCookieValue } from '../../http/http-client';

/** POST /api/auth/login and /api/auth/refresh response body. */
export interface TokenResponseDto {
  readonly accessToken: string;
  readonly expiresAt: string;
  readonly sessionExpiresAt: string;
}

/** GET /api/auth/me response body. */
export interface CurrentUserDto {
  readonly userId: string;
  readonly username: string;
  readonly firstName: string;
  readonly lastName: string;
  readonly fullName: string;
  readonly roles: string[];
  readonly permissions: string[];
}

export interface IssuedTokens {
  readonly body: TokenResponseDto;
  /** The backend's northgate_refresh cookie value. */
  readonly refreshToken: string;
}

/**
 * Client for the Northgate (Spring) backend API. It returns the backend's
 * DTOs; modules map them to their own models. For /api/auth it behaves like
 * the browser the backend expects: CSRF cookie + X-XSRF-TOKEN header, and the
 * refresh cookie on refresh and logout.
 */
export class NorthgateClient {
  constructor(private readonly http: HttpClient) {}

  async login(username: string, password: string, correlationId: string): Promise<IssuedTokens> {
    const response = await this.authPost('/api/auth/login', correlationId, { body: { username, password } });
    return { body: await response.json(), refreshToken: setCookieValue(response, 'northgate_refresh') };
  }

  async refresh(refreshToken: string, correlationId: string): Promise<IssuedTokens> {
    const response = await this.authPost('/api/auth/refresh', correlationId, { refreshToken });
    return { body: await response.json(), refreshToken: setCookieValue(response, 'northgate_refresh') };
  }

  async logout(refreshToken: string, correlationId: string): Promise<void> {
    await this.authPost('/api/auth/logout', correlationId, { refreshToken });
  }

  async getCurrentUser(accessToken: string, correlationId: string): Promise<CurrentUserDto> {
    const response = await this.http.send({
      path: '/api/auth/me',
      correlationId,
      headers: { Authorization: `Bearer ${accessToken}` },
    });
    return response.json();
  }

  /** The backend requires CSRF on its cookie-authenticated /api/auth endpoints. */
  private async authPost(
    path: string,
    correlationId: string,
    options: { body?: unknown; refreshToken?: string },
  ): Promise<Response> {
    const csrf = setCookieValue(await this.http.send({ path: '/api/auth/csrf', correlationId }), 'XSRF-TOKEN');
    const cookies = [`XSRF-TOKEN=${csrf}`];
    if (options.refreshToken) {
      cookies.push(`northgate_refresh=${options.refreshToken}`);
    }
    return this.http.send({
      path,
      correlationId,
      method: 'POST',
      body: options.body,
      headers: { Cookie: cookies.join('; '), 'X-XSRF-TOKEN': csrf },
    });
  }
}
