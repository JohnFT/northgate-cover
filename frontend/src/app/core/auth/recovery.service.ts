import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

/** Proposed BFF contract. Successful requests need no account details in the response. */
@Injectable({ providedIn: 'root' })
export class RecoveryService {
  private readonly http = inject(HttpClient);

  requestPasswordReset(username: string) {
    return firstValueFrom(this.http.post<void>('/api/auth/forgot-password', { username }));
  }

  recoverAccount(username: string, documentNumber: string) {
    return firstValueFrom(
      this.http.post<void>('/api/auth/recover-username', { username, documentNumber }),
    );
  }
}
