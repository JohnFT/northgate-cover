import { NgTemplateOutlet } from '@angular/common';
import { Component, input, TemplateRef } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';
import { ICONS } from '../../../../../shared/util/icons';
@Component({
  selector: 'app-policy-info-card',
  imports: [NgTemplateOutlet, ...FORMAT_PIPES],
  templateUrl: './policy-info-card.html',
  host: { class: 'contents' },
})
export class PolicyInfoCard {
  readonly icons = ICONS;
  readonly content = input.required<PageContent<'record'>>();
  readonly details = input.required<PolicyDetails>();
  readonly rows = input.required<TemplateRef<unknown>>();
}
