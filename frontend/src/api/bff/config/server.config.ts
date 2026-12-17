import { envBoolean, envList, envOptional } from './env';

export interface ServerConfig {
  /** Origins the site is served from (BFF_PUBLIC_ORIGINS): allowed Origin for mutations. */
  readonly publicOrigins: readonly string[];
  /** Hosts SSR renders for (SSRF protection), derived from publicOrigins. */
  readonly allowedHosts: readonly string[];
  /** Express "trust proxy" (BFF_TRUST_PROXY), for the client IP behind a proxy. */
  readonly trustProxy: boolean | string;
  /** Swagger UI at /api/docs (BFF_SWAGGER_ENABLED). Local development only. */
  readonly swaggerEnabled: boolean;
}

export function loadServerConfig(): ServerConfig {
  const publicOrigins = envList('BFF_PUBLIC_ORIGINS', 'http://localhost:4200,http://localhost:4000');
  const trustProxy = envOptional('BFF_TRUST_PROXY');
  return {
    publicOrigins,
    allowedHosts: publicOrigins.map((origin) => new URL(origin).host),
    trustProxy: trustProxy === undefined || trustProxy === 'false' ? false : trustProxy === 'true' ? true : trustProxy,
    swaggerEnabled: envBoolean('BFF_SWAGGER_ENABLED', false),
  };
}
