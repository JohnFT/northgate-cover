import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { RetryAlert } from '../../../shared/ui/retry-alert/retry-alert';
import { RecordActions } from './components/record-actions/record-actions';
import { RecordDetails } from './components/record-details/record-details';
import { RecordHeader } from './components/record-header/record-header';
import { RecordLinks } from './components/record-links/record-links';
import { RecordStatus } from './components/record-status/record-status';
import { RecordPageStore } from './record.store';

@Component({
  selector: 'app-record',
  providers: [RecordPageStore],
  imports: [
    RecordHeader,
    RecordDetails,
    RecordStatus,
    RecordActions,
    RecordLinks,
    RetryAlert,
    RouterLink,
  ],
  templateUrl: './record.html',
})
export class RecordPage {
  readonly store = inject(RecordPageStore);
}
