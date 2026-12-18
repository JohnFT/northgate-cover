import { Component, inject } from '@angular/core';
import { CountPipe, FillPipe } from '../../../core/content/format.pipes';
import { Pagination } from '../../../shared/ui/pagination/pagination';
import { RetryAlert } from '../../../shared/ui/retry-alert/retry-alert';
import { PoliciesFilters } from './components/policies-filters/policies-filters';
import { PoliciesTable } from './components/policies-table/policies-table';
import { PoliciesStore } from './policies.store';

@Component({
  selector: 'app-policies',
  providers: [PoliciesStore],
  imports: [PoliciesFilters, PoliciesTable, RetryAlert, Pagination, CountPipe, FillPipe],
  templateUrl: './policies.html',
})
export class Policies {
  readonly store = inject(PoliciesStore);
}
