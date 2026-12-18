import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { CountPipe } from '../../../../../core/content/format.pipes';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { OverviewStore } from '../../overview.store';

@Component({
  selector: 'app-dashboard-metrics',
  host: { class: 'contents' },
  imports: [PathIcon, RouterLink, CountPipe],
  templateUrl: './dashboard-metrics.html',
})
export class DashboardMetrics {
  readonly store = inject(OverviewStore);
  readonly content = input.required<PageContent<'overview'>>();
}
