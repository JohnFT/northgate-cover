import { TestBed } from '@angular/core/testing';
import { ConfirmCheckbox } from './confirm-checkbox';
it('renders confirm-checkbox with its expected input', () => {
  const f = TestBed.createComponent(ConfirmCheckbox);
  for (const [key, value] of Object.entries({ label: 'Test', disabled: true }))
    f.componentRef.setInput(key, value);
  f.detectChanges();
  expect(f.nativeElement.querySelector('input').disabled).toBe(true);
});
