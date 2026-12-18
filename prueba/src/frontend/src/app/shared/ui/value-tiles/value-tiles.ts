import { Component, input } from '@angular/core';
import { PathIcon } from '../path-icon/path-icon';

@Component({
  selector: 'app-value-tiles',
  imports: [PathIcon],
  host: { class: 'contents' },
  templateUrl: './value-tiles.html',
})
export class ValueTiles {
  readonly inset = input(false);
  readonly items = input.required<readonly string[][]>();
}
