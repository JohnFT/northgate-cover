import { TestBed } from '@angular/core/testing';
import { FilterBar } from './filter-bar';
it('disables search while loading', () => {
  const f = TestBed.createComponent(FilterBar);
  f.componentRef.setInput('disabled', true);
  f.componentRef.setInput('label', 'Search');
  f.detectChanges();
  expect(f.nativeElement.querySelector('button').disabled).toBe(true);
});
