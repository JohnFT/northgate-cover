import { Component, inject, input, output } from '@angular/core';
import type { PageContent } from '@shared/contracts/content.contract';
import { FilterBar } from '../../../../../shared/ui/filter-bar/filter-bar';

import { FormsModule } from '@angular/forms';
import { PoliciesStore } from '../../policies.store';

@Component({
  selector: 'app-policies-filters',
  host: { class: 'contents' },
  imports: [FilterBar, FormsModule],
  templateUrl: './policies-filters.html',
})
export class PoliciesFilters {
  readonly store = inject(PoliciesStore);
  readonly content = input.required<PageContent<'policies'>>();
  readonly searchRequested = output<void>();
}
