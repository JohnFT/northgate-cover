import { TestBed } from '@angular/core/testing';
import { ValueTiles } from './value-tiles';
it('renders the formatted value', () => {
  const f = TestBed.createComponent(ValueTiles);
  f.componentRef.setInput('items', [['M0 0', 'Premium', 'USD 50']]);
  f.detectChanges();
  expect(f.nativeElement.querySelector('strong').textContent).toContain('USD 50');
});
