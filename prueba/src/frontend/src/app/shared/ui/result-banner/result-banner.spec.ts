import { TestBed } from '@angular/core/testing';
import { ResultBanner } from './result-banner';
it('renders result-banner with its expected [role=status]', () => {
  const f = TestBed.createComponent(ResultBanner);
  for (const [key, value] of Object.entries({ heading: 'Title', message: 'Test' }))
    f.componentRef.setInput(key, value);
  f.detectChanges();
  expect(f.nativeElement.querySelector('[role=status]').textContent).toContain('Test');
});
