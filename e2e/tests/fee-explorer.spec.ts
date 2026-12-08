import { test, expect } from '@playwright/test';
import { loginAs, hasCreds } from '../utils/login';

/**
 * Tier-A deep spec — dataset-correctness regression test for Fee Explorer
 * (`/student-fees`, fee-explorer.component.ts).
 *
 * Verifies:
 * 1. Program filter options span the full dataset (not just page 1) via cms-infinite-select.
 * 2. Student Status filter defaults to Active & On Leave and can switch cleanly without errors.
 * 3. Academic Year and Year of Study filters apply via server-side SQL pagination without errors.
 */

test.describe('Fee Explorer — dataset correctness (not just page-scoped)', () => {
  test.skip(!hasCreds('admin'), 'E2E_ADMIN_USER/PASS not configured — see e2e/.env.example');

  test('Program filter spans the whole dataset, not just the loaded page', async ({ page }) => {
    await loginAs(page, 'admin');
    await page.goto('/student-fees');
    await page.waitForLoadState('networkidle').catch(() => {});

    const rowCount = page.locator('.row-count');
    await expect(rowCount).toBeVisible({ timeout: 10_000 });
    const total = parseInt((await rowCount.innerText()).trim(), 10);

    test.skip(
      !(total > 25),
      `only ${total} student fee rows on this environment — not enough to span multiple pages ` +
        `(default page size 25), so this regression shape can't be exercised right now`
    );

    // Jump to the last page — grab a Program value unlikely to be on page 1.
    await page.getByRole('button', { name: 'Last page' }).click();
    await page.waitForLoadState('networkidle').catch(() => {});
    const lastPageProgram = (await page.locator('td.mat-column-programName .cell-text').first().innerText()).trim();
    expect(lastPageProgram, 'expected a real program name on the last page, not the "—" empty placeholder').not.toBe('—');
    expect(lastPageProgram).not.toBe('');

    // Back to page 1 — a real user would land here before ever touching the filter.
    await page.getByRole('button', { name: 'First page' }).click();
    await page.waitForLoadState('networkidle').catch(() => {});

    // Open the cms-infinite-select Program dropdown and verify lastPageProgram is present.
    const programBtn = page.getByRole('button', { name: 'Filter by program' });
    await programBtn.click();
    const optionTexts = (await page.locator('.isel-scroll [role="option"]').allInnerTexts()).map((t) => t.trim());
    expect(
      optionTexts,
      `Program filter is missing "${lastPageProgram}" — a real value from a later page.`
    ).toContain(lastPageProgram);

    const filteredResponse = page.waitForResponse(
      (res) => res.url().includes('/student-fees/explorer') && res.url().includes('program=') && res.status() === 200
    );
    await page.locator('.isel-scroll [role="option"]', { hasText: lastPageProgram }).first().click();
    await filteredResponse;

    await expect(rowCount).toBeVisible({ timeout: 10_000 });
    const filteredTotal = parseInt((await rowCount.innerText()).trim(), 10);
    expect(filteredTotal, `filtering by "${lastPageProgram}" returned 0 results despite it existing in the data`).toBeGreaterThan(0);

    const visiblePrograms = await page.locator('td.mat-column-programName .cell-text').allInnerTexts();
    for (const p of visiblePrograms) {
      expect(p.trim(), `a row shown under the "${lastPageProgram}" filter has a different program`).toBe(lastPageProgram);
    }
  });

  test('Student Status, Academic Year, and Year of Study filters apply without error', async ({ page }) => {
    await loginAs(page, 'admin');
    await page.goto('/student-fees');
    await page.waitForLoadState('networkidle').catch(() => {});

    const failedResponses: string[] = [];
    page.on('response', (res) => {
      const type = res.request().resourceType();
      if ((type === 'xhr' || type === 'fetch') && res.status() >= 400) {
        failedResponses.push(`${res.status()} ${res.url()}`);
      }
    });

    // Verify default Student Status label is "Active & On Leave"
    const studentStatusBtn = page.getByRole('button', { name: 'Filter by student status' });
    await expect(studentStatusBtn).toContainText('Active & On Leave');

    for (const label of ['Filter by student status', 'Filter by academic year', 'Filter by year of study']) {
      const trigger = page.getByRole('button', { name: label });
      await trigger.click();
      const firstOption = page.locator('.isel-scroll [role="option"]').first();
      if ((await firstOption.count()) === 0) {
        await trigger.click();
        continue;
      }
      await firstOption.click();
      await page.waitForLoadState('networkidle').catch(() => {});
    }

    expect(failedResponses, 'applying Student Status / Academic Year / Year of Study filters errored').toEqual([]);
  });
});
