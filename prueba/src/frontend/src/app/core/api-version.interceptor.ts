import type { HttpInterceptorFn } from '@angular/common/http';

import { API_VERSION, API_VERSION_HEADER } from '@shared/contracts/common.contract';

/** Every call to the BFF (relative, or absolute during SSR) says which API version this app speaks. */
export const apiVersionInterceptor: HttpInterceptorFn = (req, next) =>
  req.url.includes('/api/')
    ? next(req.clone({ setHeaders: { [API_VERSION_HEADER]: API_VERSION } }))
    : next(req);
