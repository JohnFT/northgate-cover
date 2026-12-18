import { Component, input } from '@angular/core';
import { PathIcon } from '../path-icon/path-icon';

@Component({
  selector: 'app-detail-rows',
  imports: [PathIcon],
  host: { class: 'contents' },
  templateUrl: './detail-rows.html',
})
export class DetailRows {
  readonly items = input.required<readonly [string, string, string, boolean?][]>();
  readonly fallback = input('—');
  readonly labelWidth = input('w-32 sm:w-48');
}
