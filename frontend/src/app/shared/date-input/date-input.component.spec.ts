import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { FormControl, FormsModule, ReactiveFormsModule } from '@angular/forms';
import { describe, expect, it, vi } from 'vitest';

import { CmsDateInputComponent } from './date-input.component';

@Component({
  standalone: true,
  imports: [FormsModule, CmsDateInputComponent],
  template: `
    <label for="ng-date">Leaving Date</label>
    <cms-date-input
      inputId="ng-date"
      [(ngModel)]="dateVal"
      [disabled]="disabled()"
      [readonly]="readonly()"
      [min]="min"
      [max]="max"
    ></cms-date-input>
  `,
})
class NgModelHostComponent {
  dateVal = '2026-05-15';
  disabled = signal(false);
  readonly = signal(false);
  min: string | null = '2020-01-01';
  max: string | null = '2030-12-31';
}

@Component({
  standalone: true,
  imports: [ReactiveFormsModule, CmsDateInputComponent],
  template: `<cms-date-input inputId="fc-date" [formControl]="control"></cms-date-input>`,
})
class ReactiveHostComponent {
  control = new FormControl('2026-06-01');
}

@Component({
  standalone: true,
  imports: [CmsDateInputComponent],
  template: `
    <cms-date-input
      inputId="direct-date"
      appearance="inline"
      size="compact"
      [value]="val()"
      (valueChange)="onChanged($event)"
      ariaLabel="Filter date"
    ></cms-date-input>
  `,
})
class DirectValueHostComponent {
  val = signal('2026-09-01');
  lastEmitted = '';
  onChanged(next: string): void {
    this.lastEmitted = next;
    this.val.set(next);
  }
}

describe('CmsDateInputComponent', () => {
  it('renders a native date input paired with an accessible calendar trigger button', async () => {
    await TestBed.configureTestingModule({
      imports: [NgModelHostComponent],
    }).compileComponents();

    const fixture: ComponentFixture<NgModelHostComponent> = TestBed.createComponent(NgModelHostComponent);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    const inputEl = fixture.nativeElement.querySelector('input#ng-date[type="date"]') as HTMLInputElement;
    const triggerBtn = fixture.nativeElement.querySelector('button.cms-date-trigger') as HTMLButtonElement;

    expect(inputEl).not.toBeNull();
    expect(inputEl.value).toBe('2026-05-15');
    expect(inputEl.min).toBe('2020-01-01');
    expect(inputEl.max).toBe('2030-12-31');

    expect(triggerBtn).not.toBeNull();
    expect(triggerBtn.type).toBe('button');
    expect(triggerBtn.getAttribute('aria-label')).toBe('Open calendar');
    expect(triggerBtn.disabled).toBe(false);
    expect(triggerBtn.textContent?.trim()).toBe('calendar_today');
  });

  it('focuses the date input and invokes showPicker() when the calendar button is clicked', async () => {
    await TestBed.configureTestingModule({
      imports: [NgModelHostComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(NgModelHostComponent);
    fixture.detectChanges();

    const inputEl = fixture.nativeElement.querySelector('input#ng-date') as HTMLInputElement;
    const triggerBtn = fixture.nativeElement.querySelector('button.cms-date-trigger') as HTMLButtonElement;

    const focusSpy = vi.spyOn(inputEl, 'focus');
    const showPickerSpy = vi.fn();
    Object.defineProperty(inputEl, 'showPicker', { value: showPickerSpy, configurable: true });

    triggerBtn.click();

    expect(focusSpy).toHaveBeenCalledTimes(1);
    expect(showPickerSpy).toHaveBeenCalledTimes(1);
  });

  it('falls back to input.click() when showPicker() is unavailable', async () => {
    await TestBed.configureTestingModule({
      imports: [NgModelHostComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(NgModelHostComponent);
    fixture.detectChanges();

    const inputEl = fixture.nativeElement.querySelector('input#ng-date') as HTMLInputElement;
    const triggerBtn = fixture.nativeElement.querySelector('button.cms-date-trigger') as HTMLButtonElement;

    Object.defineProperty(inputEl, 'showPicker', { value: undefined, configurable: true });
    const clickSpy = vi.spyOn(inputEl, 'click');

    triggerBtn.click();

    expect(clickSpy).toHaveBeenCalledTimes(1);
  });

  it('syncs disabled and readonly states with the trigger button and blocks opening', async () => {
    await TestBed.configureTestingModule({
      imports: [NgModelHostComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(NgModelHostComponent);
    fixture.detectChanges();

    const inputEl = fixture.nativeElement.querySelector('input#ng-date') as HTMLInputElement;
    const triggerBtn = fixture.nativeElement.querySelector('button.cms-date-trigger') as HTMLButtonElement;
    const showPickerSpy = vi.fn();
    Object.defineProperty(inputEl, 'showPicker', { value: showPickerSpy, configurable: true });

    fixture.componentInstance.disabled.set(true);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(inputEl.disabled).toBe(true);
    expect(triggerBtn.disabled).toBe(true);
    triggerBtn.click();
    expect(showPickerSpy).not.toHaveBeenCalled();

    fixture.componentInstance.disabled.set(false);
    fixture.componentInstance.readonly.set(true);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();

    expect(inputEl.disabled).toBe(false);
    expect(inputEl.readOnly).toBe(true);
    expect(triggerBtn.disabled).toBe(true);
    triggerBtn.click();
    expect(showPickerSpy).not.toHaveBeenCalled();
  });

  it('propagates user input changes to ngModel and reactive FormControl', async () => {
    await TestBed.configureTestingModule({
      imports: [NgModelHostComponent, ReactiveHostComponent],
    }).compileComponents();

    const ngFixture = TestBed.createComponent(NgModelHostComponent);
    ngFixture.detectChanges();
    const ngInput = ngFixture.nativeElement.querySelector('input#ng-date') as HTMLInputElement;
    ngInput.value = '2026-07-20';
    ngInput.dispatchEvent(new Event('input'));
    ngFixture.detectChanges();
    expect(ngFixture.componentInstance.dateVal).toBe('2026-07-20');

    const rcFixture = TestBed.createComponent(ReactiveHostComponent);
    rcFixture.detectChanges();
    const rcInput = rcFixture.nativeElement.querySelector('input#fc-date') as HTMLInputElement;
    expect(rcInput.value).toBe('2026-06-01');

    rcInput.value = '2026-08-10';
    rcInput.dispatchEvent(new Event('input'));
    rcFixture.detectChanges();
    expect(rcFixture.componentInstance.control.value).toBe('2026-08-10');

    rcFixture.componentInstance.control.disable();
    rcFixture.detectChanges();
    const rcTrigger = rcFixture.nativeElement.querySelector('button.cms-date-trigger') as HTMLButtonElement;
    expect(rcInput.disabled).toBe(true);
    expect(rcTrigger.disabled).toBe(true);
  });

  it('supports direct [value] and (valueChange) binding with compact/inline variants', async () => {
    await TestBed.configureTestingModule({
      imports: [DirectValueHostComponent],
    }).compileComponents();

    const fixture = TestBed.createComponent(DirectValueHostComponent);
    fixture.detectChanges();

    const hostEl = fixture.nativeElement.querySelector('cms-date-input') as HTMLElement;
    const wrapperEl = fixture.nativeElement.querySelector('.cms-date-field') as HTMLElement;
    const inputEl = fixture.nativeElement.querySelector('input#direct-date') as HTMLInputElement;

    expect(hostEl.classList.contains('cms-date-host--compact')).toBe(true);
    expect(hostEl.classList.contains('cms-date-host--inline')).toBe(true);
    expect(wrapperEl.classList.contains('cms-date-field--compact')).toBe(true);
    expect(wrapperEl.classList.contains('cms-date-field--inline')).toBe(true);
    expect(inputEl.value).toBe('2026-09-01');
    expect(inputEl.getAttribute('aria-label')).toBe('Filter date');

    inputEl.value = '2026-10-15';
    inputEl.dispatchEvent(new Event('input'));
    fixture.detectChanges();

    expect(fixture.componentInstance.lastEmitted).toBe('2026-10-15');
    expect(fixture.componentInstance.val()).toBe('2026-10-15');

    fixture.componentInstance.val.set('2026-11-20');
    fixture.detectChanges();
    expect(inputEl.value).toBe('2026-11-20');
  });
});
