import { TestBed } from '@angular/core/testing';
import { Pagination } from './pagination';
it('disables previous on the first page and requests the next index', () => {
  const f = TestBed.createComponent(Pagination);
  f.componentRef.setInput('page', { page: 0, totalPages: 2 });
  f.componentRef.setInput('total', 'Two');
  f.componentRef.setInput('common', {
    actions: { previous: 'Previous', next: 'Next' },
    pageOf: 'Page',
  });
  let index = -1;
  f.componentInstance.navigate.subscribe((i) => (index = i));
  f.detectChanges();
  const buttons = f.nativeElement.querySelectorAll('button');
  expect(buttons[0].disabled).toBe(true);
  buttons[1].click();
  expect(index).toBe(1);
});
