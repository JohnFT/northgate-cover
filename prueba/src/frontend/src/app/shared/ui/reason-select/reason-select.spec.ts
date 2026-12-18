import { TestBed } from '@angular/core/testing';
import { ReasonSelect } from './reason-select';
it('renders reason-select with its expected option:nth-child(2)', () => {
  const f = TestBed.createComponent(ReasonSelect);
  for (const [key, value] of Object.entries({ label: 'Reason', choices: ['Test'], other: 'Other' }))
    f.componentRef.setInput(key, value);
  f.detectChanges();
  expect(f.nativeElement.querySelector('option:nth-child(2)').textContent).toContain('Test');
});
