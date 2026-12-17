import { CurrentUserDto, IssuedTokens } from '../../infrastructure/clients/northgate/northgate.client';
import { CurrentUser, SessionView } from '../../shared/contracts/session.contract';
import { Session } from './auth.models';

/** Backend DTOs → Session → the browser's SessionView (never tokens). */
export const AuthMapper = {
  toCurrentUser(dto: CurrentUserDto): CurrentUser {
    return {
      userId: dto.userId,
      username: dto.username,
      firstName: dto.firstName,
      lastName: dto.lastName,
      fullName: dto.fullName,
      roles: [...dto.roles],
      permissions: [...dto.permissions],
    };
  },

  toSession(id: string, user: CurrentUser, tokens: IssuedTokens): Session {
    return {
      id,
      user,
      accessToken: tokens.body.accessToken,
      accessTokenExpiresAt: Date.parse(tokens.body.expiresAt),
      refreshToken: tokens.refreshToken,
      expiresAt: Date.parse(tokens.body.sessionExpiresAt),
    };
  },

  toView(session: Session): SessionView {
    return { user: session.user, sessionExpiresAt: new Date(session.expiresAt).toISOString() };
  },
};
