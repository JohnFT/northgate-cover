import { Component, input, output } from '@angular/core';

@Component({
  selector: 'reason-select',
  templateUrl: './reason-select.html',
})
export class ReasonSelect {
  label = input.required<string>();
  choices = input.required<string[]>();
  other = input.required<string>();
  changed = output<string>();
  choice = '';
}
