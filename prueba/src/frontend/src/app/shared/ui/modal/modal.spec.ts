import { installDialogStub } from './modal.testing';
import { TestBed } from '@angular/core/testing';
import { Modal } from './modal';
installDialogStub();
it('opens a native modal and dismisses on cancel', () => {
  const fixture = TestBed.createComponent(Modal);
  fixture.componentRef.setInput('headingId', 'title');
  fixture.componentRef.setInput('closeLabel', 'Close');
  let dismissed = false;
  fixture.componentInstance.dismiss.subscribe(() => (dismissed = true));
  fixture.detectChanges();
  const dialog = fixture.nativeElement.querySelector('dialog');
  expect(dialog.open).toBe(true);
  dialog.dispatchEvent(new Event('cancel'));
  expect(dismissed).toBe(true);
  expect(dialog.open).toBe(false);
});
