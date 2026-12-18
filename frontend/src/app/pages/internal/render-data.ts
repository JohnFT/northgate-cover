import { isPlatformServer } from '@angular/common';
import { inject, PLATFORM_ID, REQUEST_CONTEXT, TransferState, makeStateKey } from '@angular/core';
import type { SsrRequestContext } from '../../core/auth/ssr-request-context';

// Consume the server result once. Null is a failed read, undefined means client navigation.
export function initialData<K extends Exclude<keyof SsrRequestContext, 'user'>>(
  field: K,
): SsrRequestContext[K] {
  const server = isPlatformServer(inject(PLATFORM_ID));
  const state = inject(TransferState);
  const key = makeStateKey<SsrRequestContext[K]>('workspace.' + field);
  if (server) {
    const context = inject(REQUEST_CONTEXT) as SsrRequestContext | null;
    const value = context?.[field] ?? null;
    state.set(key, value as SsrRequestContext[K]);
    return value as SsrRequestContext[K];
  }
  const data = state.get(key, undefined as SsrRequestContext[K]);
  state.remove(key);
  return data;
}
