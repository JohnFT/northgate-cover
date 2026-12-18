import { isPlatformBrowser } from '@angular/common';
import { HttpClient } from '@angular/common/http';
import {
  Component,
  DestroyRef,
  PLATFORM_ID,
  effect,
  inject,
  input,
  signal,
  untracked,
} from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import type { Page } from '@shared/contracts/common.contract';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicySummary, PremiumMovement } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';

/**
 * The premium ledger of one policy (R05), in ledger order. It is read in the
 * browser only, and again whenever the projected policy changes.
 */
@Component({
  selector: 'app-policy-movements',
  imports: [RouterLink, ...FORMAT_PIPES],
  templateUrl: './policy-movements.html',
})
export class PolicyMovements {
  readonly policy = input.required<PolicySummary>();
  readonly content = input.required<PageContent<'record'>>();
  private readonly http = inject(HttpClient);
  private readonly destroy = inject(DestroyRef);
  /** Undefined while loading, null when the read failed. */
  protected readonly page = signal<Page<PremiumMovement> | null | undefined>(undefined);

  constructor() {
    const browser = isPlatformBrowser(inject(PLATFORM_ID));
    // A new summary object means the projection moved: read the ledger again.
    effect(() => {
      const id = this.policy().policyId;
      if (browser) untracked(() => this.load(id));
    });
  }

  protected load(policyId = this.policy().policyId, page = 0) {
    this.page.set(undefined);
    this.http
      .get<Page<PremiumMovement>>(`/api/policies/${policyId}/movements`, {
        params: { page, size: 10 },
      })
      .pipe(takeUntilDestroyed(this.destroy))
      .subscribe({
        next: (value) => this.page.set(value),
        error: () => this.page.set(null),
      });
  }
}
