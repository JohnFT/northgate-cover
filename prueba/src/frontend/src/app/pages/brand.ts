import { Component, input } from '@angular/core';

@Component({
  selector: 'app-brand',
  host: {
    class:
      'inline-flex items-center gap-2.5 text-base leading-normal font-semibold tracking-tight whitespace-nowrap',
  },
  template: `
    <img src="northgate-mark.svg?v=4" width="32" height="32" alt="" />
    @if (label()) {
      <span>{{ name() }}</span>
    }
  `,
})
export class Brand {
  readonly name = input.required<string>();
  /** Hidden in the collapsed sidebar: the mark alone. */
  readonly label = input(true);
}
