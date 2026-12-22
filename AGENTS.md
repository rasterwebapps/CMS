# OneCMS — Workspace Agent Rules

## Frontend UI, Dynamic Theme Colour & Dark-Mode Gate (Mandatory)

Apply these guardrails automatically to every new or modified Angular screen in `frontend/`:

1. **Zero hardcoded colors in component SCSS or templates.**
   - Never hardcode light-mode backgrounds, text, borders, focus rings, or brand accents (`#ffffff`, `#0f172a`, `#0f766e`, `#f0fdfa`, `rgba(15, 118, 110, ...)`, etc.).
   - Exception: `#ffffff` is allowed only as foreground text/checkmarks placed directly on solid `--cms-primary` or `--cms-danger` fills.
   - Always use canonical `--cms-*` tokens defined in `frontend/src/styles.scss` and `frontend/src/app/core/theme/theme.service.ts` (`--cms-bg-card`, `--cms-bg-muted`, `--cms-bg-subtle`, `--cms-bg-hover`, `--cms-text-primary`, `--cms-text-secondary`, `--cms-text-muted`, `--cms-border-default`, `--cms-border-light`, `--cms-primary`, `--cms-primary-hover`, `--cms-primary-light`, `--cms-primary-alpha-*`, and semantic `--cms-success` / `--cms-warning` / `--cms-danger` / `--cms-info` + `*-light`).
   - Verify every `var(--cms-*)` token you use actually exists in `styles.scss` or `theme.service.ts` (e.g., never use undefined `--cms-bg-surface`; use `--cms-bg-card`).

2. **Themed checkboxes, radios, and interactive controls.**
   - Never use raw unstyled `<input type="checkbox">` for table or form selection. Always use `<mat-checkbox color="primary">` (with Select All / indeterminate support in multi-select tables and row selection highlights via `--cms-primary-alpha-8`).
   - Set `accent-color: var(--cms-primary)` on any native checkbox/radio inputs as a safeguard.

3. **No inline `style="..."` in HTML templates.**
   - Put all spacing, sizing, layout, and color rules in component/shared SCSS using `--cms-*` tokens.

4. **OneCMS design-system & accessibility consistency.**
   - Match reference screens (`fee-explorer`, `receipts-list`): `--cms-font-display` titles with italic `--cms-primary` accents, `font-variant-numeric: tabular-nums` on amounts/KPIs, `--cms-font-mono` on IDs/codes/OTPs, `<cms-flyout-panel>` for slide-over drawers, `type="button"` on non-submit buttons, and proper ARIA roles (`role="tablist"`, `role="dialog" aria-modal="true"`).

5. **Pre-completion audit.**
   - Before finishing any new or refactored screen, grep its `.scss` and `.html` files for hardcoded hex colors, `style=`, and `type="checkbox"`, and verify Light Mode, Dark Mode, and Theme Colour switching.

## Angular UI Rule: Datepicker Fields
- Never render a bare date input or datepicker without a visible, clickable calendar icon trigger.
- Always place the calendar icon consistently on the right side (suffix/addon) using the project's existing UI library and icon set.
- Clicking the icon must open/toggle the calendar popup; icon buttons must use `type="button"`, `aria-label="Open calendar"`, `cursor: pointer`, and respect disabled/readonly states.
- Ensure text padding prevents overlap with the icon on desktop and mobile viewports.
- Reuse the project's shared datepicker wrapper/component whenever one exists instead of creating one-off date inputs.