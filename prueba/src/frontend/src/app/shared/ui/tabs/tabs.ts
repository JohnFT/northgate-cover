import { NgTemplateOutlet } from '@angular/common';
import { Component, ElementRef, input, signal, TemplateRef, viewChildren } from '@angular/core';

@Component({ selector: 'app-tabs', imports: [NgTemplateOutlet], templateUrl: './tabs.html' })
export class Tabs {
  readonly prefix = input.required<string>();
  readonly label = input.required<string>();
  readonly items = input.required<readonly { label: string; panel: TemplateRef<unknown> }[]>();
  readonly selected = signal(0);
  readonly buttons = viewChildren<ElementRef<HTMLButtonElement>>('tab');
  move(event: KeyboardEvent, index: number) {
    const n = this.items().length;
    const next = new Map([
      ['ArrowRight', (index + 1) % n],
      ['ArrowLeft', (index + n - 1) % n],
      ['Home', 0],
      ['End', n - 1],
    ]).get(event.key);
    if (next === undefined) return;
    event.preventDefault();
    this.selected.set(next);
    this.buttons()[next].nativeElement.focus();
  }
}
