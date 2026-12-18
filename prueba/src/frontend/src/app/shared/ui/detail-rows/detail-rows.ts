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
  /** Width of the term, icon included (icon + gap = 3.5rem = w-14). */
  readonly labelWidth = input('w-46 sm:w-62');
}
