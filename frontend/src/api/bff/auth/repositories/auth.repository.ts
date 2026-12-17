import { HttpClient, setCookieValue } from '../../core/http-client';
import type { CurrentUser } from '@shared/contracts/session.contract';

/** Tokens the backend issued on login or refresh. */
export interface IssuedTokens {
  readonly accessToken: string;
  readonly accessTokenExpiresAt: number;
  readonly sessionExpiresAt: number;
  /** The backend's northgate_refresh cookie value. */
  readonly refreshToken: string;
}

/**
 * The backend's /api/auth. It behaves like the browser the backend expects:
 * CSRF cookie + X-XSRF-TOKEN header, and the refresh cookie on refresh and
 * logout. Backend DTOs stay in this file.
 */
export class AuthRepository {
  constructor(private readonly http: HttpClient) {}

  async login(username: string, password: string, correlationId: string): Promise<IssuedTokens> {
    const response = await this.authPost('/api/auth/login', correlationId, {
      body: { username, password },
    });
    return toIssuedTokens(await response.json(), setCookieValue(response, 'northgate_refresh'));
  }

  async refresh(refreshToken: string, correlationId: string): Promise<IssuedTokens> {
    const response = await this.authPost('/api/auth/refresh', correlationId, { refreshToken });
    return toIssuedTokens(await response.json(), setCookieValue(response, 'northgate_refresh'));
  }

  async logout(refreshToken: string, correlationId: string): Promise<void> {
    await this.authPost('/api/auth/logout', correlationId, { refreshToken });
  }

  async getCurrentUser(accessToken: string, correlationId: string): Promise<CurrentUser> {
    const response = await this.http.send({
      path: '/api/auth/me',
      correlationId,
      headers: { Authorization: `Bearer ${accessToken}` },
    });
    return toCurrentUser(await response.json());
  }

  /** The backend requires CSRF on its cookie-authenticated /api/auth endpoints. */
  private async authPost(
    path: string,
    correlationId: string,
    options: { body?: unknown; refreshToken?: string },
  ): Promise<Response> {
    const csrf = setCookieValue(
      await this.http.send({ path: '/api/auth/csrf', correlationId }),
      'XSRF-TOKEN',
    );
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

/** POST /api/auth/login and /api/auth/refresh response body. */
interface TokenResponseDto {
  readonly accessToken: string;
  readonly expiresAt: string;
  readonly sessionExpiresAt: string;
}

/** GET /api/auth/me response body. */
interface CurrentUserDto {
  readonly userId: string;
  readonly username: string;
  readonly firstName: string;
  readonly lastName: string;
  readonly fullName: string;
  readonly roles: string[];
  readonly permissions: string[];
}

function toIssuedTokens(dto: TokenResponseDto, refreshToken: string): IssuedTokens {
  return {
    accessToken: dto.accessToken,
    accessTokenExpiresAt: Date.parse(dto.expiresAt),
    sessionExpiresAt: Date.parse(dto.sessionExpiresAt),
    refreshToken,
  };
}

/** Copies only the documented fields. */
function toCurrentUser(dto: CurrentUserDto): CurrentUser {
  return {
    userId: dto.userId,
    username: dto.username,
    firstName: dto.firstName,
    lastName: dto.lastName,
    fullName: dto.fullName,
    roles: [...dto.roles],
    permissions: [...dto.permissions],
  };
}
