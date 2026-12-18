import { TestBed } from '@angular/core/testing';
import { ActionMenu } from './action-menu';
it('returns focus on Escape and closes on outside clicks', () => {
  const fixture = TestBed.createComponent(ActionMenu);
  fixture.componentRef.setInput('label', 'Actions');
  fixture.componentRef.setInput('items', [{ label: 'Copy', run: () => undefined }]);
  fixture.detectChanges();
  const trigger = fixture.nativeElement.querySelector('button');
  trigger.click();
  expect(document.activeElement?.getAttribute('role')).toBe('menuitem');
  document.activeElement?.dispatchEvent(
    new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }),
  );
  expect(document.activeElement).toBe(trigger);
  trigger.click();
  document.body.click();
  fixture.detectChanges();
  expect(trigger.getAttribute('aria-expanded')).toBe('false');
});
