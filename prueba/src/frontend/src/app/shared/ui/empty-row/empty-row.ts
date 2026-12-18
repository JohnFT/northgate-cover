import { Component, input } from '@angular/core';

@Component({ selector: 'tr[app-empty-row]', imports: [], templateUrl: './empty-row.html' })
export class EmptyRow {
  readonly columns = input.required<number>();
  readonly message = input.required<string>();
}
