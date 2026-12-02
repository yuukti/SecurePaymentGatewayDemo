import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { CircularProgress, Box } from '@mui/material';
import { AuthProvider, useAuth } from './auth/AuthContext';
import { AppLayout } from './layouts/AppLayout';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { CustomersPage } from './pages/CustomersPage';
import { ProductsPage } from './pages/ProductsPage';
import { OrdersPage } from './pages/OrdersPage';
import { PaymentsPage } from './pages/PaymentsPage';
import { IntegrationsAndTaxPage } from './pages/IntegrationsAndTaxPage';
import { SecurityLabPage } from './pages/SecurityLabPage';
import { DpdpPage } from './pages/DpdpPage';
import { AuditLogsPage } from './pages/AuditLogsPage';
import { ApiDocsPage } from './pages/ApiDocsPage';
import { SystemConfigPage } from './pages/SystemConfigPage';
import { ProfilePage } from './pages/ProfilePage';

const ProtectedRoute: React.FC<{ title: string; adminOnly?: boolean; children: React.ReactNode }> = ({
  title,
  adminOnly,
  children,
}) => {
  const { user, loading, isAdmin } = useAuth();
  if (loading) {
    return (
      <Box sx={{ display: 'flex', justifyContent: 'center', alignItems: 'center', minHeight: '100vh' }}>
        <CircularProgress aria-label="Loading session" />
      </Box>
    );
  }
  if (!user) return <Navigate to="/login" replace />;
  if (adminOnly && !isAdmin) return <Navigate to="/" replace />;
  return <AppLayout title={title}>{children}</AppLayout>;
};

export const App: React.FC = () => {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route path="/" element={<ProtectedRoute title="Security & Operations Dashboard"><DashboardPage /></ProtectedRoute>} />
          <Route path="/customers" element={<ProtectedRoute title="Customer & User Management" adminOnly><CustomersPage /></ProtectedRoute>} />
          <Route path="/products" element={<ProtectedRoute title="Products & Pricing"><ProductsPage /></ProtectedRoute>} />
          <Route path="/orders" element={<ProtectedRoute title="Order Management"><OrdersPage /></ProtectedRoute>} />
          <Route path="/payments" element={<ProtectedRoute title="Payment Management"><PaymentsPage /></ProtectedRoute>} />
          <Route path="/integrations" element={<ProtectedRoute title="UPPCL Consumers, External Webhooks & Configurable Taxes"><IntegrationsAndTaxPage /></ProtectedRoute>} />
          <Route path="/security-lab" element={<ProtectedRoute title="Security Attack & Defense Lab"><SecurityLabPage /></ProtectedRoute>} />
          <Route path="/dpdp" element={<ProtectedRoute title="Data Privacy & Consent Management (DPDP)"><DpdpPage /></ProtectedRoute>} />
          <Route path="/audit" element={<ProtectedRoute title="Audit Logs & Security Events"><AuditLogsPage /></ProtectedRoute>} />
          <Route path="/api-docs" element={<ProtectedRoute title="API Documentation (Swagger / OpenAPI)"><ApiDocsPage /></ProtectedRoute>} />
          <Route path="/system-config" element={<ProtectedRoute title="System Configuration"><SystemConfigPage /></ProtectedRoute>} />
          <Route path="/profile" element={<ProtectedRoute title="Profile & Session Security"><ProfilePage /></ProtectedRoute>} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
};
