import { Component, input } from '@angular/core';

@Component({ selector: 'status-chip', template: '<b class="chip">{{ label() }}</b>' })
export class StatusChip {
  label = input.required<string>();
}
