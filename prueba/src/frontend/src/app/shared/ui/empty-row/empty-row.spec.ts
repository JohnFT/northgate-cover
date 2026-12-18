import { TestBed } from '@angular/core/testing';
import { EmptyRow } from './empty-row';
it('spans all columns', () => {
  const f = TestBed.createComponent(EmptyRow);
  f.componentRef.setInput('columns', 7);
  f.componentRef.setInput('message', 'Empty');
  f.detectChanges();
  expect(f.nativeElement.querySelector('td').colSpan).toBe(7);
});
