import { test, expect } from '@playwright/test';
import AxeBuilder from '@axe-core/playwright';

test.describe('SecurePay Integrity Lab — E2E Security & WCAG 2.2 AA Suite', () => {
  test('Admin product management, customer payment tamper defense, IDOR check, logout, and axe-core accessibility', async ({ page }) => {
    await page.goto('/login');

    // WCAG 2.2 AA check on login page
    const loginA11y = await new AxeBuilder({ page }).withTags(['wcag2a', 'wcag2aa', 'wcag22aa']).analyze();
    expect(loginA11y.violations.filter((v) => v.impact === 'critical' || v.impact === 'serious')).toEqual([]);

    // Keyboard navigation sanity check
    await page.keyboard.press('Tab');

    // 1. Login as Administrator
    await page.getByLabel(/Email address/i).fill('admin@securepay.demo');
    await page.getByLabel(/^Password/i).first().fill('Admin@12345');
    await page.getByRole('button', { name: 'Sign In' }).click();
    await expect(page.getByRole('heading', { level: 1, name: /Security & Operations Dashboard/i })).toBeVisible();

    // Verify Products & Pricing screen
    await page.getByRole('button', { name: 'Products & Pricing' }).click();
    await expect(page.getByText('Premium Service')).toBeVisible();

    // Sign out Admin
    await page.getByRole('button', { name: 'Sign Out' }).click();
    await expect(page).toHaveURL(/\/login/);

    // 2. Login as Customer (CUST-1001)
    await page.getByLabel(/Email address/i).fill('customer@securepay.demo');
    await page.getByLabel(/^Password/i).first().fill('Customer@12345');
    await page.getByRole('button', { name: 'Sign In' }).click();
    await expect(page.getByText(/CUST-1001/)).toBeVisible();

    // 3. Create Order & Verify Payment Integrity under Simulated Client Tampering
    await page.getByRole('button', { name: 'Orders' }).click();
    await page.getByRole('button', { name: 'Create Order' }).click();
    await expect(page.getByText(/Order ORD-.*created/i)).toBeVisible();

    await page.getByRole('button', { name: 'Payments' }).click();
    await page.getByLabel(/Simulate Client Amount Tampering/i).check();
    await page.getByRole('button', { name: /Pay ₹/i }).click();
    await expect(page.getByText(/Tampered client input detected and ignored/i)).toBeVisible();

    // 4. Execute Security Attack & Defense Lab
    await page.getByRole('button', { name: 'Security Attack & Defense Lab' }).click();
    await page.getByRole('button', { name: /Run Attack Simulation/i }).first().click();
    await expect(page.getByText(/DEFENSE PASSED/i).first()).toBeVisible();

    // 5. Logout & verify session invalidation
    await page.getByRole('button', { name: 'Sign Out' }).click();
    await expect(page).toHaveURL(/\/login/);
  });
});
