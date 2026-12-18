import { Component, input } from '@angular/core';
import { ICONS } from '../../util/icons';
import { PathIcon } from '../path-icon/path-icon';

@Component({
  selector: 'form[app-filter-bar]',
  imports: [PathIcon],
  host: { class: 'card mt-6 mb-6 flex flex-wrap items-end gap-4 p-6' },
  templateUrl: './filter-bar.html',
})
export class FilterBar {
  readonly disabled = input.required<boolean>();
  readonly label = input.required<string>();
  readonly icons = ICONS;
}
