import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import {
  AbstractControl,
  FormBuilder,
  ReactiveFormsModule,
  ValidationErrors,
  Validators,
} from '@angular/forms';
import { Router } from '@angular/router';

import { AuthService } from '../../core/auth/auth.service';
import { AuthLayout } from '../auth-layout';

/** The backend password policy (northgate.identity.password.*). */
export const PASSWORD_MIN_LENGTH = 15;
const PASSWORD_MAX_LENGTH = 128;

/**
 * /change-password. Required right after signing in with a temporary password
 * (every other page redirects here), and open to any signed-in user. On
 * success the backend ends every session: the user signs in again.
 */
@Component({
  selector: 'app-change-password-page',
  imports: [ReactiveFormsModule, AuthLayout],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './change-password-page.html',
})
export class ChangePasswordPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly required = this.auth.passwordChangeRequired();
  protected readonly minLength = PASSWORD_MIN_LENGTH;
  protected readonly form = inject(FormBuilder).nonNullable.group(
    {
      currentPassword: ['', [Validators.required, Validators.maxLength(PASSWORD_MAX_LENGTH)]],
      newPassword: [
        '',
        [
          Validators.required,
          Validators.minLength(PASSWORD_MIN_LENGTH),
          Validators.maxLength(PASSWORD_MAX_LENGTH),
        ],
      ],
      confirmPassword: ['', Validators.required],
    },
    { validators: [matching, different] },
  );
  protected readonly visible = signal(false);
  protected readonly submitting = signal(false);
  protected readonly error = signal<string | null>(null);

  protected async submit(): Promise<void> {
    if (this.form.invalid || this.submitting()) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    try {
      const { currentPassword, newPassword } = this.form.getRawValue();
      await this.auth.changePassword(currentPassword, newPassword);
      await this.router.navigate(['/login'], { queryParams: { passwordChanged: 1 } });
    } catch (error) {
      if (error instanceof HttpErrorResponse && error.status === 401) {
        // The session ended (expired, or revoked elsewhere): sign in again
        await this.auth.reload();
        await this.router.navigateByUrl('/login');
        return;
      }
      this.error.set(messageFor(error));
      this.form.controls.currentPassword.reset();
    } finally {
      this.submitting.set(false);
    }
  }

  protected async signOut(): Promise<void> {
    await this.auth.logout().catch(() => undefined);
    await this.router.navigateByUrl('/login');
  }
}

function matching(group: AbstractControl): ValidationErrors | null {
  const { newPassword, confirmPassword } = group.value as Record<string, string>;
  return confirmPassword && newPassword !== confirmPassword ? { mismatch: true } : null;
}

function different(group: AbstractControl): ValidationErrors | null {
  const { currentPassword, newPassword } = group.value as Record<string, string>;
  return newPassword && currentPassword === newPassword ? { reused: true } : null;
}

function messageFor(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) {
    return 'The service is unavailable. Try again later.';
  }
  const code = (error.error as { code?: string } | null)?.code;
  switch (code) {
    case 'INVALID_PASSWORD':
      return 'The current password is not correct.';
    case 'PASSWORD_POLICY_VIOLATION':
      return `The new password must have between ${PASSWORD_MIN_LENGTH} and ${PASSWORD_MAX_LENGTH} characters.`;
    case 'PASSWORD_REUSE_NOT_ALLOWED':
      return 'Choose a password different from the current one.';
    case 'CREDENTIALS_LOCKED':
      return 'Your account is temporarily locked. Try again later.';
  }
  switch (error.status) {
    case 429:
      return 'Too many attempts. Wait a minute and try again.';
    case 403:
      return 'Your security session expired. Reload the page and try again.';
    default:
      return 'The service is unavailable. Try again later.';
  }
}
