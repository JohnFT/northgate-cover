import { Component, input, output } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { Money } from '@shared/contracts/common.contract';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';
import { InfoNote } from '../../../../../shared/ui/info-note/info-note';
import { SummaryCard } from '../../../../../shared/ui/summary-card/summary-card';
@Component({
  selector: 'app-scheduled-cancellation-card',
  imports: [SummaryCard, InfoNote, RouterLink, ...FORMAT_PIPES],
  templateUrl: './scheduled-cancellation-card.html',
  host: { class: 'contents' },
})
export class ScheduledCancellationCard {
  readonly content = input.required<PageContent<'record'>>();
  readonly details = input.required<PolicyDetails>();
  readonly refund = input<Money | null>(null);
  readonly history = output<void>();
}
