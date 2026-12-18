import { Component, input } from '@angular/core';

@Component({
  selector: 'status-chip',
  template:
    '@if(bold()){<b class="chip" [attr.data-state]="state()">{{ label() }}</b>}@else{<span class="chip" [attr.data-state]="state()">{{ label() }}</span>}',
})
export class StatusChip {
  readonly state = input<string>();
  readonly bold = input(true);
  label = input.required<string>();
}
