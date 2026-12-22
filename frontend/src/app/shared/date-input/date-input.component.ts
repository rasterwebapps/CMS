import {
  Component,
  ElementRef,
  computed,
  forwardRef,
  input,
  linkedSignal,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { ControlValueAccessor, NG_VALUE_ACCESSOR } from '@angular/forms';
import { MatIconModule } from '@angular/material/icon';

@Component({
  selector: 'cms-date-input',
  standalone: true,
  imports: [MatIconModule],
  templateUrl: './date-input.component.html',
  styleUrl: './date-input.component.scss',
  host: {
    '[class.cms-date-host--compact]': 'size() === "compact"',
    '[class.cms-date-host--inline]': 'appearance() === "inline"',
  },
  providers: [
    {
      provide: NG_VALUE_ACCESSOR,
      useExisting: forwardRef(() => CmsDateInputComponent),
      multi: true,
    },
  ],
})
export class CmsDateInputComponent implements ControlValueAccessor {
  readonly inputId = input<string>('');
  readonly name = input<string>('');
  readonly value = input<string | null | undefined>(undefined);
  readonly min = input<string | null | undefined>(null);
  readonly max = input<string | null | undefined>(null);
  readonly readonly = input<boolean>(false);
  readonly disabled = input<boolean>(false);
  readonly required = input<boolean>(false);
  readonly invalid = input<boolean>(false);
  readonly ariaLabel = input<string>('');
  readonly buttonAriaLabel = input<string>('Open calendar');
  readonly autocomplete = input<string>('');
  readonly size = input<'default' | 'compact'>('default');
  readonly appearance = input<'default' | 'inline'>('default');

  readonly valueChange = output<string>();

  private readonly dateInputRef = viewChild<ElementRef<HTMLInputElement>>('dateInput');

  protected readonly internalValue = linkedSignal<string>(() => this.value() ?? '');
  private readonly cvaDisabled = signal<boolean>(false);
  protected readonly isDisabled = computed(() => this.disabled() || this.cvaDisabled());
  protected readonly isTriggerDisabled = computed(() => this.isDisabled() || this.readonly());

  private onChange: (value: string) => void = () => {};
  private onTouched: () => void = () => {};

  writeValue(val: string | null | undefined): void {
    this.internalValue.set(val ?? '');
  }

  registerOnChange(fn: (value: string) => void): void {
    this.onChange = fn;
  }

  registerOnTouched(fn: () => void): void {
    this.onTouched = fn;
  }

  setDisabledState(isDisabled: boolean): void {
    this.cvaDisabled.set(isDisabled);
  }

  protected onInput(event: Event): void {
    const next = (event.target as HTMLInputElement).value;
    if (next !== this.internalValue()) {
      this.internalValue.set(next);
      this.onChange(next);
      this.valueChange.emit(next);
    }
  }

  protected onBlur(): void {
    this.onTouched();
  }

  protected openPicker(): void {
    if (this.isTriggerDisabled()) {
      return;
    }
    const inputEl = this.dateInputRef()?.nativeElement;
    if (!inputEl) {
      return;
    }
    inputEl.focus();
    if (typeof inputEl.showPicker === 'function') {
      try {
        inputEl.showPicker();
        return;
      } catch {
        // Fallback below if browser restricts showPicker() in current context
      }
    }
    inputEl.click();
  }
}
