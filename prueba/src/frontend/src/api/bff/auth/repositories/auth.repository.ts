import type { BackendName } from '@shared/contracts/session.contract';
import type { components } from '../../core/backend-api';
import { HttpClient, setCookieValue } from '../../core/http-client';
import { BffError } from '../../shared/errors';
import type { ChangePasswordRequest, CurrentUser } from '@shared/contracts/session.contract';

/** Tokens the backend issued on login or refresh. */
export interface IssuedTokens {
  readonly accessToken: string;
  readonly accessTokenExpiresAt: number;
  readonly sessionExpiresAt: number;
  /** The backend's northgate_refresh cookie value. */
  readonly refreshToken: string;
  /** Backend that issued the tokens. */
  readonly backend: BackendName;
}

/** Where to send a temporary password the backend just stored. */
export interface TemporaryPasswordRecipient {
  readonly email: string;
  readonly firstName: string;
  readonly expiresAt: number;
}

/**
 * The backend's /api/auth. It behaves like the browser the backend expects:
 * CSRF cookie + X-XSRF-TOKEN header, and the refresh cookie on refresh and
 * logout. Backend DTOs stay in this file.
 */
export class AuthRepository {
  constructor(
    private readonly http: HttpClient,
    /** BFF_SERVICE_KEY, for the endpoints only the BFF may call. */
    private readonly serviceKey?: string,
  ) {}

  async login(
    username: string,
    password: string,
    correlationId: string,
    backend: BackendName,
  ): Promise<IssuedTokens> {
    const response = await this.authPost('/api/auth/login', correlationId, backend, {
      body: { username, password },
    });
    return toIssuedTokens(await response.json(), setCookieValue(response, 'northgate_refresh'), backend);
  }

  async refresh(refreshToken: string, correlationId: string, backend: BackendName): Promise<IssuedTokens> {
    const response = await this.authPost('/api/auth/refresh', correlationId, backend, { refreshToken });
    return toIssuedTokens(await response.json(), setCookieValue(response, 'northgate_refresh'), backend);
  }

  async logout(refreshToken: string, correlationId: string, backend: BackendName): Promise<void> {
    await this.authPost('/api/auth/logout', correlationId, backend, { refreshToken });
  }

  /** Bearer only: the backend requires no CSRF here. It answers 204 and revokes every session. */
  async changePassword(
    accessToken: string,
    request: ChangePasswordRequest,
    correlationId: string,
    backend: BackendName,
  ): Promise<void> {
    const body: ChangePasswordRequestDto = {
      currentPassword: request.currentPassword,
      newPassword: request.newPassword,
    };
    await this.http.send({
      path: '/api/auth/change-password',
      correlationId,
      method: 'POST',
      body,
      headers: { Authorization: `Bearer ${accessToken}` },
      backend,
    });
  }

  /** False without BFF_SERVICE_KEY: forgotten passwords are off. */
  /** The requested backend if it is configured, else the default one. */
  backendFor(requested?: BackendName): BackendName {
    if (requested === undefined) {
      return this.http.defaultBackend;
    }
    if (!this.http.available.includes(requested)) {
      throw BffError.backendUnavailable(`Backend ${requested} is not configured`);
    }
    return requested;
  }

  get canIssueTemporaryPasswords(): boolean {
    return !!this.serviceKey;
  }

  /**
   * Stores a temporary password for whoever `login` names (BFF only: service
   * key). The recipient, or null when nothing must be sent (unknown user, no
   * email, or one sent less than a minute ago).
   */
  async issueTemporaryPassword(
    login: string,
    temporaryPassword: string,
    correlationId: string,
  ): Promise<TemporaryPasswordRecipient | null> {
    if (!this.serviceKey) {
      throw BffError.backendUnavailable('BFF_SERVICE_KEY is not set');
    }
    const body: IssueTemporaryPasswordRequestDto = { login, temporaryPassword };
    const response = await this.http.send({
      path: '/api/auth/temporary-password',
      correlationId,
      method: 'POST',
      body,
      headers: { 'X-Service-Key': this.serviceKey },
    });
    if (response.status === 204) {
      return null;
    }
    const dto = (await response.json()) as TemporaryPasswordRecipientDto;
    return { email: dto.email, firstName: dto.firstName, expiresAt: Date.parse(dto.expiresAt) };
  }

  async getCurrentUser(
    accessToken: string,
    correlationId: string,
    backend: BackendName,
  ): Promise<CurrentUser> {
    const response = await this.http.send({
      path: '/api/auth/me',
      correlationId,
      headers: { Authorization: `Bearer ${accessToken}` },
      backend,
    });
    return toCurrentUser(await response.json(), backend);
  }

  /** The backend requires CSRF on its cookie-authenticated /api/auth endpoints. */
  private async authPost(
    path: string,
    correlationId: string,
    backend: BackendName,
    options: { body?: unknown; refreshToken?: string },
  ): Promise<Response> {
    const csrf = setCookieValue(
      await this.http.send({ path: '/api/auth/csrf', correlationId, backend }),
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
      backend,
    });
  }
}

// Backend DTOs, generated from the backend's OpenAPI (npm run api:generate).
/** POST /api/auth/refresh response body; the login response adds userId and is read the same way. */
type TokenResponseDto = components['schemas']['RefreshTokenResponse'];
type CurrentUserDto = components['schemas']['CurrentUserResponse'];
type ChangePasswordRequestDto = components['schemas']['ChangePasswordRequest'];
type IssueTemporaryPasswordRequestDto = components['schemas']['IssueTemporaryPasswordRequest'];
type TemporaryPasswordRecipientDto = components['schemas']['TemporaryPasswordRecipientResponse'];

function toIssuedTokens(dto: TokenResponseDto, refreshToken: string, backend: BackendName): IssuedTokens {
  return {
    backend,
    accessToken: dto.accessToken,
    accessTokenExpiresAt: Date.parse(dto.expiresAt),
    sessionExpiresAt: Date.parse(dto.sessionExpiresAt),
    refreshToken,
  };
}

/** Copies only the documented fields. */
function toCurrentUser(dto: CurrentUserDto, backend: BackendName): CurrentUser {
  return {
    backend,
    userId: dto.userId,
    username: dto.username,
    email: dto.email,
    firstName: dto.firstName,
    lastName: dto.lastName,
    fullName: dto.fullName,
    roles: [...dto.roles],
    permissions: [...dto.permissions],
    passwordChangeRequired: dto.passwordChangeRequired,
  };
}
