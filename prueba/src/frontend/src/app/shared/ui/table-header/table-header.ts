import { Component, input } from '@angular/core';

@Component({
  selector: 'thead[app-table-header]',
  imports: [],
  host: { class: '' },
  templateUrl: './table-header.html',
})
export class TableHeader {
  readonly labels = input.required<readonly string[]>();
  /** Indexes of the columns aligned to the end (numbers, actions). */
  readonly alignEnd = input<readonly number[]>([]);
}
