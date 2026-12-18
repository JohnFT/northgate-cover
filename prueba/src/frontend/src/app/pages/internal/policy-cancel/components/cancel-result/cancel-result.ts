import { Component, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';
import { PolicyCommand } from '../../../policy/policy-command';
@Component({
  selector: 'app-cancel-result',
  imports: [RouterLink, ...FORMAT_PIPES],
  templateUrl: './cancel-result.html',
  host: { class: 'contents' },
})
export class CancelResult {
  readonly content = input.required<PageContent<'record'>>();
  readonly details = input.required<PolicyDetails>();
  readonly cmd = input.required<PolicyCommand>();
  readonly retry = output<number>();
}
