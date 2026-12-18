import { TestBed } from '@angular/core/testing';
import { TableHeader } from './table-header';
it('keeps column order', () => {
  const f = TestBed.createComponent(TableHeader);
  f.componentRef.setInput('labels', ['Name', 'Date']);
  f.detectChanges();
  expect(f.nativeElement.querySelectorAll('th')[1].textContent).toBe('Date');
});

it('aligns the requested columns to the end', () => {
  const f = TestBed.createComponent(TableHeader);
  f.componentRef.setInput('labels', ['Name', 'Actions']);
  f.componentRef.setInput('alignEnd', [1]);
  f.detectChanges();
  const cells = f.nativeElement.querySelectorAll('th');
  expect(cells[0].classList.contains('text-right')).toBe(false);
  expect(cells[1].classList.contains('text-right')).toBe(true);
});
