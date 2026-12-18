import { randomBytes } from 'node:crypto';

import type { Mailer, MailMessage } from '../../core/mailer';
import { BffError } from '../../shared/errors';
import type { AuthRepository, TemporaryPasswordRecipient } from '../repositories/auth.repository';

/**
 * Forgotten passwords. The BFF generates a temporary password, the backend
 * stores it (next to the current one, which keeps working) and says where to
 * send it, and the BFF emails it. Signing in with it makes it the password,
 * and the backend then requires changing it before anything else.
 */
export class PasswordResetService {
  constructor(
    private readonly northgate: AuthRepository,
    private readonly mailer: Mailer,
    /** Public origin of the site, for the sign-in link in the email. */
    private readonly siteOrigin: string,
  ) {}

  /**
   * Returns at once and does the work in the background, so the response
   * takes the same time whether or not the account exists: the backend only
   * hashes and stores a password for real accounts, and only those get an
   * email. Failures are logged, never reported to the browser (that would
   * reveal the account too). Only a missing BFF_SERVICE_KEY, which says
   * nothing about any account, fails the request (503).
   */
  requestTemporaryPassword(login: string, correlationId: string): void {
    if (!this.northgate.canIssueTemporaryPasswords) {
      throw BffError.backendUnavailable('BFF_SERVICE_KEY is not set');
    }
    void this.issueAndSend(login, correlationId).catch((error: unknown) => {
      console.error(
        `[bff] forgotten password request failed (correlationId=${correlationId})`,
        error,
      );
    });
  }

  private async issueAndSend(login: string, correlationId: string): Promise<void> {
    const temporaryPassword = generateTemporaryPassword();
    const recipient = await this.northgate.issueTemporaryPassword(
      login,
      temporaryPassword,
      correlationId,
    );
    if (recipient) {
      await this.mailer.send(temporaryPasswordEmail(recipient, temporaryPassword, this.siteOrigin));
    }
  }
}

/** 24 URL-safe characters (144 random bits): within the backend policy (15..128). */
export function generateTemporaryPassword(): string {
  return randomBytes(18).toString('base64url');
}

function temporaryPasswordEmail(
  recipient: TemporaryPasswordRecipient,
  temporaryPassword: string,
  siteOrigin: string,
): MailMessage {
  const signIn = `${siteOrigin}/login`;
  const minutes = Math.max(1, Math.round((recipient.expiresAt - Date.now()) / 60_000));
  const text = [
    `Hola ${recipient.firstName},`,
    '',
    'Recibimos una solicitud para recuperar tu contraseña de Northgate Cover.',
    '',
    `Contraseña temporal: ${temporaryPassword}`,
    '',
    `Inicia sesión en ${signIn} con tu usuario o tu correo y esta contraseña en los próximos ${minutes} minutos.`,
    'Al entrar se te pedirá elegir una contraseña nueva.',
    '',
    'Si no lo pediste, ignora este correo: tu contraseña actual sigue funcionando.',
  ].join('\n');
  const html = `<p>Hola ${escapeHtml(recipient.firstName)},</p>
<p>Recibimos una solicitud para recuperar tu contraseña de Northgate Cover.</p>
<p>Contraseña temporal: <strong style="font-family:monospace">${escapeHtml(temporaryPassword)}</strong></p>
<p>Inicia sesión en <a href="${escapeHtml(signIn)}">${escapeHtml(signIn)}</a> con tu usuario o tu correo y esta contraseña en los próximos ${minutes} minutos. Al entrar se te pedirá elegir una contraseña nueva.</p>
<p>Si no lo pediste, ignora este correo: tu contraseña actual sigue funcionando.</p>`;
  return {
    to: recipient.email,
    subject: 'Tu contraseña temporal de Northgate Cover',
    text,
    html,
  };
}

function escapeHtml(value: string): string {
  return value
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}
