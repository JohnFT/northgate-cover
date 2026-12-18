import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { PageContent } from '@shared/contracts/content.contract';
import { CountPipe, DayPipe, FillPipe } from '../../../../../core/content/format.pipes';
import { OverviewStore } from '../../overview.store';

@Component({
  selector: 'app-dashboard-tasks',
  host: { class: 'contents' },
  imports: [RouterLink, CountPipe, DayPipe, FillPipe],
  templateUrl: './dashboard-tasks.html',
})
export class DashboardTasks {
  readonly store = inject(OverviewStore);
  readonly content = input.required<PageContent<'overview'>>();
}
