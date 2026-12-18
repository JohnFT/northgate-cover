import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { DayPipe, MoneyPipe } from '../../../../../core/content/format.pipes';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { RetryAlert } from '../../../../../shared/ui/retry-alert/retry-alert';
import { StatusChip } from '../../../../../shared/ui/status-chip/status-chip';
import { TableHeader } from '../../../../../shared/ui/table-header/table-header';
import { OverviewStore } from '../../overview.store';

@Component({
  selector: 'app-dashboard-recent-policies',
  host: { class: 'contents' },
  imports: [TableHeader, PathIcon, RetryAlert, StatusChip, RouterLink, MoneyPipe, DayPipe],
  templateUrl: './dashboard-recent-policies.html',
})
export class DashboardRecentPolicies {
  readonly store = inject(OverviewStore);
  readonly content = input.required<PageContent<'overview'>>();
}
