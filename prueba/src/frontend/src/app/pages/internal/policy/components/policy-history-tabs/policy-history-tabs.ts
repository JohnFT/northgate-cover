import { NgTemplateOutlet } from '@angular/common';
import { Component, input, TemplateRef } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicyDetails } from '@shared/contracts/policy.contract';
import { FORMAT_PIPES } from '../../../../../core/content/format.pipes';
import { ICONS } from '../../../../../shared/util/icons';
import { PolicyMovements } from '../policy-movements/policy-movements';
@Component({
  selector: 'app-policy-history-tabs',
  imports: [PolicyMovements, RouterLink, NgTemplateOutlet, ...FORMAT_PIPES],
  templateUrl: './policy-history-tabs.html',
  host: { class: 'contents' },
})
export class PolicyHistoryTabs {
  readonly icons = ICONS;
  readonly content = input.required<PageContent<'record'>>();
  readonly details = input.required<PolicyDetails>();
  readonly rows = input.required<TemplateRef<unknown>>();
  protected readonly tabs = ['overview', 'endorsements', 'movements', 'history'] as const;
  tab: (typeof this.tabs)[number] = 'movements';
}
