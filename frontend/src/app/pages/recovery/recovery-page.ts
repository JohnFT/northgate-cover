import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { RecoveryService } from '../../core/auth/recovery.service';
import { AuthLayout } from '../auth-layout';

/** /forgot-password: emails a temporary password (username or email). */
@Component({
  selector: 'app-recovery-page',
  imports: [RouterLink, AuthLayout, ReactiveFormsModule],
  templateUrl: './recovery-page.html',
})
export class RecoveryPage {
  private readonly recovery = inject(RecoveryService);
  protected readonly form = inject(FormBuilder).nonNullable.group({
    login: ['', [Validators.required, Validators.pattern(/\S/), Validators.maxLength(254)]],
  });
  protected readonly pending = signal(false);
  protected readonly sent = signal(false);
  protected readonly error = signal('');

  protected async submit() {
    if (this.pending() || this.sent()) return;
    this.error.set('');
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
      this.error.set(
        status === 429
          ? 'Too many requests. Please try again later.'
          : status === 403
            ? 'Refresh the page and try again.'
            : 'Recovery is unavailable. Try again later or contact your Platform Administrator.',
      );
    } finally {
      this.pending.set(false);
    }
  }
}
