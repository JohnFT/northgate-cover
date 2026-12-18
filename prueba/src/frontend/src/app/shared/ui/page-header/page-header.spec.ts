import { TestBed } from '@angular/core/testing';
import { PageHeader } from './page-header';
it('renders page-header with its expected h1', () => {
  const f = TestBed.createComponent(PageHeader);
  for (const [key, value] of Object.entries({ title: 'Test', lead: 'Description' }))
    f.componentRef.setInput(key, value);
  f.detectChanges();
  expect(f.nativeElement.querySelector('h1').textContent).toContain('Test');
});
