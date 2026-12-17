import { HttpServiceConfig } from '../../config/services.config';
import { HttpClient } from './http-client';

export function createHttpClient(config: HttpServiceConfig): HttpClient {
  return new HttpClient(config.baseUrl, config.timeoutMs);
}
