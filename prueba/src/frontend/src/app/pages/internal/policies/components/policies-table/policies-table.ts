import { Component, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';
import type { Page } from '@shared/contracts/common.contract';
import type { PageContent } from '@shared/contracts/content.contract';
import type { PolicySummary } from '@shared/contracts/policy.contract';
import { DayPipe, MoneyPipe } from '../../../../../core/content/format.pipes';
import { EmptyRow } from '../../../../../shared/ui/empty-row/empty-row';
import { PathIcon } from '../../../../../shared/ui/path-icon/path-icon';
import { StatusChip } from '../../../../../shared/ui/status-chip/status-chip';
import { TableHeader } from '../../../../../shared/ui/table-header/table-header';
import { PoliciesStore } from '../../policies.store';

@Component({
  selector: 'app-policies-table',
  host: { class: 'contents' },
  imports: [TableHeader, PathIcon, StatusChip, EmptyRow, RouterLink, MoneyPipe, DayPipe],
  templateUrl: './policies-table.html',
})
export class PoliciesTable {
  readonly store = inject(PoliciesStore);
  readonly items = input.required<Page<PolicySummary>>();
  readonly content = input.required<PageContent<'policies'>>();
}
