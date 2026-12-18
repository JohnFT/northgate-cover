import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideTestContent, settle } from '../../core/content/content.testing';
import { CreateUser } from './create-user';

it('previews role permissions and restores a customized preset', async () => {
  TestBed.configureTestingModule({
    providers: [provideRouter([]), provideHttpClient(), provideTestContent()],
  });
  const fixture = TestBed.createComponent(CreateUser);
  await settle(fixture);
  const root: HTMLElement = fixture.nativeElement;
  const count = () => root.querySelectorAll('input[type=checkbox]:checked').length;
  expect(count()).toBe(7);
  const roles = root.querySelectorAll<HTMLInputElement>('input[type=radio]');
  roles[1].click();
  fixture.detectChanges();
  expect(count()).toBe(5);
  roles[2].click();
  fixture.detectChanges();
  expect(count()).toBe(24);
  root.querySelector<HTMLInputElement>('input[type=checkbox]')!.click();
  fixture.detectChanges();
  expect(count()).toBe(23);
  root.querySelector<HTMLButtonElement>('button:not(:disabled)')!.click();
  fixture.detectChanges();
  expect(count()).toBe(24);
});
