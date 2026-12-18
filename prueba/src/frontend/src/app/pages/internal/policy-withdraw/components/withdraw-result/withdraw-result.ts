import { Component, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';
import { PageHeader } from '../../../../../shared/ui/page-header/page-header';
import { ResultBanner } from '../../../../../shared/ui/result-banner/result-banner';
import { SummaryCard } from '../../../../../shared/ui/summary-card/summary-card';
import { PolicyCommand } from '../../../policy/policy-command';
@Component({
  selector: 'app-withdraw-result',
  imports: [PageHeader, SummaryCard, ResultBanner, RouterLink, ...FORMAT_PIPES],
  templateUrl: './withdraw-result.html',
  host: { class: 'contents' },
})
export class WithdrawResult {
  readonly content = input.required<PageContent<'record'>>();
  readonly details = input.required<PolicyDetails>();
  readonly cmd = input.required<PolicyCommand>();
  readonly retry = output<number>();
}
