import { RouterLink } from '@angular/router';
import { Component, inject, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';
import { PolicyDetailsStore } from '../../../policy/policy-details.store';
@Component({
  selector: 'app-policy-versions-card',
  imports: [RouterLink, ...FORMAT_PIPES],
  templateUrl: './policy-versions-card.html',
  host: { class: 'contents' },
})
export class PolicyVersionsCard {
  readonly content = input.required<PageContent<'record'>>();
  readonly details = input.required<PolicyDetails>();
  readonly store = inject(PolicyDetailsStore);
}
