import { HttpErrorResponse } from '@angular/common/http';
import { ChangeDetectionStrategy, Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';

import type { PageTexts } from '@shared/contracts/content.contract';
import type { BackendName } from '@shared/contracts/session.contract';
import { AuthService } from '../../core/auth/auth.service';
import { injectPageContent } from '../../core/content/page-content';
import { AuthLayout } from '../auth-layout';

type LoginError = keyof PageTexts<'login'>['errors'];

@Component({
  selector: 'app-login-page',
  imports: [ReactiveFormsModule, RouterLink, AuthLayout],
  changeDetection: ChangeDetectionStrategy.OnPush,
  templateUrl: './login-page.html',
})
export class LoginPage {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  protected readonly content = injectPageContent('login', (t) => t.title);

  protected readonly form = inject(FormBuilder).nonNullable.group({
    username: ['', [Validators.required, Validators.maxLength(254)]],
    password: ['', [Validators.required, Validators.maxLength(128)]],
    backend: [''],
  });
  /** Set by /change-password after a successful change (?passwordChanged=1). */
  protected readonly passwordChanged =
    inject(ActivatedRoute).snapshot.queryParamMap.get('passwordChanged') === '1';
  protected readonly visible = signal(false);
  protected readonly submitting = signal(false);
  protected readonly error = signal<LoginError | null>(null);

  protected async submit(): Promise<void> {
    if (this.form.invalid || this.submitting()) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    try {
      const { username, password, backend } = this.form.getRawValue();
      await this.auth.login(username, password, (backend || undefined) as BackendName | undefined);
      // A temporary password must be replaced before anything else
      await this.router.navigateByUrl(
        this.auth.passwordChangeRequired() ? '/change-password' : '/',
      );
    } catch (error) {
      this.error.set(errorOf(error));
      this.form.controls.password.reset();
    } finally {
      this.submitting.set(false);
    }
  }
}

function errorOf(error: unknown): LoginError {
  switch (error instanceof HttpErrorResponse ? error.status : 0) {
    case 401:
      // The backend does not distinguish these cases, and neither should the UI.
      return 'invalid';
    case 429:
      return 'tooMany';
    case 403:
      return 'expired';
    default:
      return 'unavailable';
  }
}
