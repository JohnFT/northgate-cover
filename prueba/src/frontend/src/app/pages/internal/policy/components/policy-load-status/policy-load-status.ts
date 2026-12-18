import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { PolicyDetailsStore } from '../../policy-details.store';

@Component({
  selector: 'app-policy-load-status',
  templateUrl: './policy-load-status.html',
  host: { class: 'contents' },
})
export class PolicyLoadStatus {
  readonly content = input.required<PageContent<'record'>>();
  readonly store = inject(PolicyDetailsStore);
}
