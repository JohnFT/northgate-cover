import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import type { ForgotPasswordRequest } from '@shared/contracts/session.contract';

/**
 * Account recovery through the BFF. Successful requests need no account
 * details in the response. recover-username is still a proposed contract: the
 * BFF does not implement it yet (404).
 */
@Injectable({ providedIn: 'root' })
export class RecoveryService {
  private readonly http = inject(HttpClient);

  /** Always 202; emails a temporary password if the username or email names an account. */
  requestPasswordReset(login: string) {
    const body: ForgotPasswordRequest = { login };
    return firstValueFrom(this.http.post<void>('/api/auth/forgot-password', body));
  }

  recoverAccount(username: string, documentNumber: string) {
    return firstValueFrom(
      this.http.post<void>('/api/auth/recover-username', { username, documentNumber }),
    );
  }
}
