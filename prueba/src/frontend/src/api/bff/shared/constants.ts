export const HEADERS = {
  correlationId: 'X-Correlation-ID',
  csrf: 'X-XSRF-TOKEN',
  /** UUID chosen by the browser per command; a retry reuses it unchanged. */
  idempotencyKey: 'Idempotency-Key',
} as const;

export const COOKIES = {
  /** Readable by Angular, which copies it into the X-XSRF-TOKEN header. */
  csrf: 'XSRF-TOKEN',
  /** HttpOnly session id; __Host- requires Secure (plain HTTP uses the short name). */
  session: (secure: boolean) => (secure ? '__Host-ng_session' : 'ng_session'),
} as const;
