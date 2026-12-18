export const ORIGIN = 'http://localhost:4200';

/** A minimal browser: keeps cookies, sends Origin, copies XSRF-TOKEN like Angular. */
export class Browser {
  readonly cookies = new Map<string, string>();
  lastSetCookies: string[] = [];

  constructor(private readonly baseUrl: string) {}

  async csrf(): Promise<void> {
    await this.request('GET', '/api/auth/csrf');
  }

  async login(username = 'admin', password = 'correct-password'): Promise<Response> {
    await this.csrf();
    return this.request('POST', '/api/auth/login', { username, password });
  }

  async request(
    method: string,
    path: string,
    body?: unknown,
    extraHeaders: Record<string, string> = {},
  ): Promise<Response> {
    const headers: Record<string, string> = { Origin: ORIGIN, ...extraHeaders };
    if (this.cookies.size > 0) {
      headers['Cookie'] = [...this.cookies]
        .map(([k, v]) => `${k}=${encodeURIComponent(v)}`)
        .join('; ');
    }
    const xsrf = this.cookies.get('XSRF-TOKEN');
    if (method !== 'GET' && xsrf && !('X-XSRF-TOKEN' in extraHeaders)) {
      headers['X-XSRF-TOKEN'] = xsrf;
    }
    if (body !== undefined) {
      headers['Content-Type'] = 'application/json';
    }
    const response = await fetch(this.baseUrl + path, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
    this.lastSetCookies = response.headers.getSetCookie();
    for (const header of this.lastSetCookies) {
      const [pair] = header.split(';');
      const index = pair.indexOf('=');
      const name = pair.slice(0, index);
      const value = decodeURIComponent(pair.slice(index + 1));
      if (/Max-Age=0/i.test(header) || value === '') {
        this.cookies.delete(name);
      } else {
        this.cookies.set(name, value);
      }
    }
    return response;
  }
}
