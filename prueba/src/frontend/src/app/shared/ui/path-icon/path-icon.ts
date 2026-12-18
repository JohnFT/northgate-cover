import { Component, input } from '@angular/core';

@Component({
  selector: 'app-path-icon',
  host: { class: 'contents' },
  imports: [],
  templateUrl: './path-icon.html',
})
export class PathIcon {
  readonly path = input.required<string>();
  readonly size = input(20);
}
