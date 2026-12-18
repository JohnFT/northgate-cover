import { isPlatformServer } from '@angular/common';
import { inject, PLATFORM_ID, REQUEST_CONTEXT, TransferState, makeStateKey } from '@angular/core';
import type { WorkspaceData } from '../../core/auth/ssr-request-context';

// Consume the server result once. Null is a failed read, undefined means client navigation.
export function initialData<K extends Exclude<keyof WorkspaceData, 'user'>>(
  field: K,
): WorkspaceData[K] {
  const server = isPlatformServer(inject(PLATFORM_ID));
  const state = inject(TransferState);
  const key = makeStateKey<WorkspaceData[K]>('workspace.' + field);
  if (server) {
    const context = inject(REQUEST_CONTEXT) as WorkspaceData | null;
    const value = context?.[field] ?? null;
    state.set(key, value as WorkspaceData[K]);
    return value as WorkspaceData[K];
  }
  const data = state.get(key, undefined as WorkspaceData[K]);
  state.remove(key);
  return data;
}
