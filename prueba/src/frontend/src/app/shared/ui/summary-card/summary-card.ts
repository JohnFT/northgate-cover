import { Component, input } from '@angular/core';

@Component({
  selector: 'summary-card',
  host: { class: 'card block min-w-0 p-5 text-base' },
  templateUrl: './summary-card.html',
})
export class SummaryCard {
  heading = input.required<string>();
  hint = input('');
  left = input(false);
  rows = input<(string | number | null | undefined)[][]>([]);
}
