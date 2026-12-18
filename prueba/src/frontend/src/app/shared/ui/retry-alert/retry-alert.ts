import { Component, input, output } from '@angular/core';

@Component({
  selector: 'app-retry-alert',
  host: { class: 'contents' },
  imports: [],
  templateUrl: './retry-alert.html',
})
export class RetryAlert {
  readonly message = input.required<string>();
  readonly label = input.required<string>();
  readonly spacing = input.required<string>();
  readonly retry = output<void>();
}
