import { envOptional, envString } from './env';

export interface HttpServiceConfig {
  readonly baseUrl: string;
  readonly timeoutMs: number;
}

/** Downstream services the BFF calls. */
export interface ServicesConfig {
  /** Spring backend (BFF_BACKEND_URL), on the private network. */
  readonly northgate: HttpServiceConfig;
  /**
   * Redis (BFF_REDIS_URL, for example redis://:password@127.0.0.1:6379) for
   * sessions and the refresh lock. Unset: in memory, one instance only.
   */
  readonly redis: { readonly url?: string };
}

export function loadServicesConfig(): ServicesConfig {
  return {
    northgate: {
      baseUrl: envString('BFF_BACKEND_URL', 'http://127.0.0.1:8080').replace(/\/$/, ''),
      timeoutMs: 10_000,
    },
    redis: { url: envOptional('BFF_REDIS_URL') },
  };
}
