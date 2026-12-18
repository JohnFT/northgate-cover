import { Component, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicySummary } from '@shared/contracts/policy.contract';
import { StatusChip } from '../status-chip/status-chip';

@Component({
  imports: [StatusChip],
  selector: 'policy-strip',
  templateUrl: './policy-strip.html',
})
export class PolicyStrip {
  policy = input.required<PolicySummary>();
  labels = input.required<PageContent<'record'>['texts']['screen']>();
  status = input(true);
}
