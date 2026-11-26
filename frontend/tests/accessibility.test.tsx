import React from 'react';
import { describe, it, expect, vi } from 'vitest';
import { render, screen } from '@testing-library/react';
import { ThemeProvider } from '@mui/material';
import { MemoryRouter } from 'react-router-dom';
import axe from 'axe-core';
import { theme } from '../src/theme/theme';
import { AuthProvider } from '../src/auth/AuthContext';
import { LoginPage } from '../src/pages/LoginPage';
import { apiClient } from '../src/api/client';

describe('WCAG 2.2 AA Accessibility & Login Screen Checks', () => {
  it('renders accessible login form with zero critical/serious axe-core violations', async () => {
    vi.spyOn(apiClient, 'get').mockRejectedValueOnce(new Error('unauthenticated'));

    const { container } = render(
      <ThemeProvider theme={theme}>
        <AuthProvider>
          <MemoryRouter>
            <LoginPage />
          </MemoryRouter>
        </AuthProvider>
      </ThemeProvider>
    );

    expect(screen.getByRole('heading', { level: 1, name: /SecurePay Integrity Lab/i })).toBeInTheDocument();
    expect(screen.getByLabelText(/Email address/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/^Password/i, { selector: 'input' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Show password/i })).toHaveAttribute('aria-pressed', 'false');

    const results = await axe.run(container);
    const severe = results.violations.filter((v) => v.impact === 'critical' || v.impact === 'serious');
    expect(severe).toEqual([]);
  });
});
