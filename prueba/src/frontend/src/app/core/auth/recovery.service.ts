import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';

import type { ForgotPasswordRequest } from '@shared/contracts/session.contract';

/** Forgotten passwords through the BFF. The response never says whether the account exists. */
@Injectable({ providedIn: 'root' })
export class RecoveryService {
  private readonly http = inject(HttpClient);

  /** Always 202; emails a temporary password if the username or email names an account. */
  requestPasswordReset(login: string) {
    const body: ForgotPasswordRequest = { login };
    return firstValueFrom(this.http.post<void>('/api/auth/forgot-password', body));
  }
}
