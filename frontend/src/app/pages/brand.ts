import { Component } from '@angular/core';

@Component({
  selector: 'app-brand',
  template: `
    <img src="northgate-mark.svg?v=4" width="32" height="32" alt="" />
    <span>Northgate Cover</span>
  `,
  styles: `
    :host {
      display: inline-flex;
      align-items: center;
      gap: 10px;
      color: var(--brand-color, #000000);
      font:
        600 16px/1.5 Inter,
        system-ui,
        sans-serif;
      letter-spacing: -0.4px;
      white-space: nowrap;
    }
    span {
      display: var(--brand-label, inline);
    }
  `,
})
export class Brand {}
