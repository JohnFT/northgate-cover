import { Component, input, output } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import type { CancelSimulation } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';
import { PremiumCalculation } from '../../../policy/components/premium-calculation/premium-calculation';
@Component({
  selector: 'app-cancel-simulation-panel',
  imports: [PremiumCalculation, ...FORMAT_PIPES],
  templateUrl: './cancel-simulation-panel.html',
  host: { class: 'contents' },
})
export class CancelSimulationPanel {
  readonly content = input.required<PageContent<'record'>>();
  readonly preview = input.required<CancelSimulation | null>();
  readonly calculating = input.required<boolean>();
  readonly previewError = input.required<string | null>();
  readonly retry = output<void>();
}
