/** Typed access to environment variables. Empty values count as unset. */
export function envString(name: string, fallback: string): string {
  const value = process.env[name];
  return value === undefined || value === '' ? fallback : value;
}

export function envOptional(name: string): string | undefined {
  const value = process.env[name];
  return value === undefined || value === '' ? undefined : value;
}

export function envBoolean(name: string, fallback: boolean): boolean {
  const value = envOptional(name);
  return value === undefined ? fallback : value.toLowerCase() === 'true';
}

export function envList(name: string, fallback: string): string[] {
  return envString(name, fallback)
    .split(',')
    .map((item) => item.trim().replace(/\/$/, ''))
    .filter((item) => item.length > 0);
}

export function isProduction(): boolean {
  return process.env['NODE_ENV'] === 'production';
}
