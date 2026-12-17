import { LoginRequest } from '../../shared/contracts/session.contract';
import { BffError } from '../../shared/errors/bff-error';

/** Body of POST /api/auth/login; limits match the backend's LoginRequest. */
export function validateLoginRequest(body: unknown): LoginRequest {
  const { username, password } = (body ?? {}) as Record<string, unknown>;
  if (!isText(username, 100) || !isText(password, 128)) {
    throw BffError.validation('username and password are required');
  }
  return { username, password };
}

function isText(value: unknown, maxLength: number): value is string {
  return typeof value === 'string' && value.trim().length > 0 && value.length <= maxLength;
}
