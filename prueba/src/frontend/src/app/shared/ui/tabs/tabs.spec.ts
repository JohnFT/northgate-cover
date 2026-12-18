import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Tabs } from './tabs';
@Component({
  imports: [Tabs],
  template: `<ng-template #a>A</ng-template><ng-template #b>B</ng-template>
    <app-tabs
      prefix="test"
      label="Test"
      [items]="[
        { label: 'A', panel: a },
        { label: 'B', panel: b },
      ]"
    />`,
})
class Host {}
it('wraps selection and focus with the left arrow', () => {
  const fixture = TestBed.createComponent(Host);
  fixture.detectChanges();
  const tabs = fixture.nativeElement.querySelectorAll('button');
  tabs[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowLeft' }));
  fixture.detectChanges();
  expect(document.activeElement).toBe(tabs[1]);
  expect(tabs[1].getAttribute('aria-selected')).toBe('true');
  expect(fixture.nativeElement.querySelector('[role=tabpanel]:not([hidden])').textContent).toBe(
    'B',
  );
});
