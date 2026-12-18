import { TestBed } from '@angular/core/testing';
import { TableHeader } from './table-header';
it('keeps column order', () => {
  const f = TestBed.createComponent(TableHeader);
  f.componentRef.setInput('labels', ['Name', 'Date']);
  f.detectChanges();
  expect(f.nativeElement.querySelectorAll('th')[1].textContent).toBe('Date');
});
