import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { FillPipe } from '../../../core/content/format.pipes';
import { PathIcon } from '../../../shared/ui/path-icon/path-icon';
import { DashboardMetrics } from './components/dashboard-metrics/dashboard-metrics';
import { DashboardQuickActions } from './components/dashboard-quick-actions/dashboard-quick-actions';
import { DashboardRecentPolicies } from './components/dashboard-recent-policies/dashboard-recent-policies';
import { DashboardRecentQuotes } from './components/dashboard-recent-quotes/dashboard-recent-quotes';
import { DashboardTasks } from './components/dashboard-tasks/dashboard-tasks';
import { OverviewStore } from './overview.store';

@Component({
  selector: 'app-overview',
  providers: [OverviewStore],
  imports: [
    DashboardMetrics,
    DashboardTasks,
    DashboardQuickActions,
    DashboardRecentQuotes,
    DashboardRecentPolicies,
    PathIcon,
    RouterLink,
    FillPipe,
  ],
  templateUrl: './overview.html',
})
export class Overview {
  readonly store = inject(OverviewStore);
}
