import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';

import type { PageTexts } from '@shared/contracts/content.contract';
import { RecoveryService } from '../../core/auth/recovery.service';
import { injectPageContent } from '../../core/content/page-content';
import { AuthLayout } from '../../shared/ui/auth-layout/auth-layout';

type RecoveryError = keyof PageTexts<'forgotPassword'>['errors'];

/** /forgot-password: emails a temporary password (username or email). */
@Component({
  selector: 'app-recovery-page',
  imports: [RouterLink, AuthLayout, ReactiveFormsModule],
  templateUrl: './recovery-page.html',
})
export class RecoveryPage {
  private readonly recovery = inject(RecoveryService);
  protected readonly content = injectPageContent('forgotPassword', (t) => t.title);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    login: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(254)]],
  });
  protected readonly pending = signal(false);
  protected readonly sent = signal(false);
  protected readonly error = signal<RecoveryError | null>(null);

  protected async submit() {
    if (this.pending() || this.sent()) return;
    this.error.set(null);
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.pending.set(true);
    try {
      await this.recovery.requestPasswordReset(this.form.getRawValue().login.trim());
      this.form.reset();
      this.sent.set(true);
    } catch (err) {
      const status = err instanceof HttpErrorResponse ? err.status : 0;
      this.error.set(status === 429 ? 'tooMany' : status === 403 ? 'expired' : 'unavailable');
    } finally {
      this.pending.set(false);
    }
  }
}
