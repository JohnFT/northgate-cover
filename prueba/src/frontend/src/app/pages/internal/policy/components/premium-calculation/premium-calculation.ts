import { Component, input } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import type { CancelSimulation, EndorseSimulation } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';
@Component({
  selector: 'app-premium-calculation',
  imports: [...FORMAT_PIPES],
  templateUrl: './premium-calculation.html',
  host: { class: 'contents' },
})
export class PremiumCalculation {
  readonly content = input.required<PageContent<'record'>>();
  readonly preview = input.required<EndorseSimulation | CancelSimulation>();
  protected factor(value: number) {
    return new Intl.NumberFormat(this.content().format.locale, {
      minimumFractionDigits: 2,
      maximumFractionDigits: 10,
    }).format(value);
  }
}
