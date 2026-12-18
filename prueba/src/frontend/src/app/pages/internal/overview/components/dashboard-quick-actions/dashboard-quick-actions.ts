import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { OverviewStore } from '../../overview.store';

@Component({
  selector: 'app-dashboard-quick-actions',
  host: { class: 'contents' },
  imports: [PathIcon, RouterLink],
  templateUrl: './dashboard-quick-actions.html',
})
export class DashboardQuickActions {
  readonly store = inject(OverviewStore);
  readonly content = input.required<PageContent<'overview'>>();
}
