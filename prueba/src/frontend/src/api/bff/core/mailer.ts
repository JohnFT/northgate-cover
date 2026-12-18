import nodemailer from 'nodemailer';

/** An email the BFF sends. */
export interface MailMessage {
  readonly to: string;
  readonly subject: string;
  readonly text: string;
  readonly html: string;
}

/** Sends email. SMTP in every environment; tests pass their own. */
export interface Mailer {
  send(message: MailMessage): Promise<void>;
}

/**
 * SMTP (BFF_SMTP_URL): Mailpit locally (docker compose), a real relay in
 * production. One pooled transport per process.
 */
export function createSmtpMailer(service: {
  readonly smtpUrl: string;
  readonly from: string;
}): Mailer {
  const transport = nodemailer.createTransport(service.smtpUrl);
  return {
    async send(message) {
      await transport.sendMail({ from: service.from, ...message });
    },
  };
}

/**
 * Without BFF_SMTP_URL (development only): prints the email to the console
 * instead of sending it. Startup refuses it when NODE_ENV=production.
 */
export const consoleMailer: Mailer = {
  async send(message) {
    console.warn(
      `[bff] BFF_SMTP_URL is not set: email to ${message.to} not sent (development only)\n` +
        `Subject: ${message.subject}\n\n${message.text}`,
    );
  },
};
