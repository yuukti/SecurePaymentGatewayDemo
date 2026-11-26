import React from 'react';
import {
  Alert,
  Box,
  Card,
  CardContent,
  Chip,
  Grid2 as Grid,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
  CircularProgress,
} from '@mui/material';
import {
  BarChart,
  Bar,
  XAxis,
  YAxis,
  Tooltip,
  ResponsiveContainer,
  PieChart,
  Pie,
  Cell,
  Legend,
} from 'recharts';
import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { LoginAttempt, SecurityEvent } from '../types/api';

interface AdminDashboardData {
  totalCustomers: number;
  totalProducts: number;
  totalOrders: number;
  totalPayments: number;
  successfulPayments: number;
  failedPayments: number;
  pendingPayments: number;
  reconciledPayments: number;
  totalSecurityEvents: number;
  blockedAttacks: number;
  failedLogins: number;
  jwtValidationFailures: number;
  paymentTamperingAttempts: number;
  unauthorizedAccessAttempts: number;
  recentLoginAttempts: LoginAttempt[];
  recentSecurityEvents: SecurityEvent[];
}

interface CustomerDashboardData {
  availableProductsCount: number;
  totalOrders: number;
  pendingPayments: number;
  successfulPayments: number;
  failedPayments: number;
  recentSecurityNotifications: SecurityEvent[];
}

const PIE_COLORS = ['#15803d', '#b45309', '#b91c1c'];

export const DashboardPage: React.FC = () => {
  const { isAdmin, user } = useAuth();

  const adminQuery = useQuery({
    queryKey: ['admin-dashboard'],
    queryFn: async () => (await apiClient.get<AdminDashboardData>('/admin/dashboard')).data,
    enabled: isAdmin,
  });

  const custQuery = useQuery({
    queryKey: ['customer-dashboard'],
    queryFn: async () => (await apiClient.get<CustomerDashboardData>('/customers/me/dashboard')).data,
    enabled: !isAdmin,
  });

  if (isAdmin) {
    if (adminQuery.isLoading) return <CircularProgress aria-label="Loading dashboard" />;
    const d = adminQuery.data;
    if (!d) return <Alert severity="error">Unable to load administrator metrics.</Alert>;

    const paymentChart = [
      { name: 'Success', value: d.successfulPayments },
      { name: 'Pending', value: d.pendingPayments },
      { name: 'Failed', value: d.failedPayments },
    ];

    const securityChart = [
      { category: 'Blocked Attacks', count: d.blockedAttacks },
      { category: 'Tampering', count: d.paymentTamperingAttempts },
      { category: 'Unauth / IDOR', count: d.unauthorizedAccessAttempts },
      { category: 'JWT Invalid', count: d.jwtValidationFailures },
      { category: 'Failed Logins', count: d.failedLogins },
    ];

    const kpis = [
      { label: 'Registered Customers', value: d.totalCustomers, color: '#0f3d6e' },
      { label: 'Active Products', value: d.totalProducts, color: '#0d766e' },
      { label: 'Total Orders', value: d.totalOrders, color: '#1d4ed8' },
      { label: 'Total Payments', value: d.totalPayments, color: '#15803d' },
      { label: 'Security Events', value: d.totalSecurityEvents, color: '#b45309' },
      { label: 'Blocked Attacks', value: d.blockedAttacks, color: '#b91c1c' },
      { label: 'Tampering Attempts', value: d.paymentTamperingAttempts, color: '#991b1b' },
      { label: 'Reconciled Payments', value: d.reconciledPayments, color: '#047857' },
    ];

    return (
      <Stack spacing={3}>
        <Grid container spacing={2}>
          {kpis.map((k) => (
            <Grid key={k.label} size={{ xs: 6, sm: 4, md: 3 }}>
              <Card sx={{ borderTop: `4px solid ${k.color}` }}>
                <CardContent>
                  <Typography variant="body2" color="text.secondary">
                    {k.label}
                  </Typography>
                  <Typography variant="h2" sx={{ mt: 0.5, fontSize: '1.8rem' }}>
                    {k.value}
                  </Typography>
                </CardContent>
              </Card>
            </Grid>
          ))}
        </Grid>

        <Grid container spacing={2}>
          <Grid size={{ xs: 12, md: 7 }}>
            <Card>
              <CardContent>
                <Typography variant="h3" gutterBottom>
                  Security Telemetry &amp; Blocked Attacks
                </Typography>
                <Box sx={{ width: '100%', height: 270 }} aria-label="Security telemetry bar chart">
                  <ResponsiveContainer>
                    <BarChart data={securityChart}>
                      <XAxis dataKey="category" />
                      <YAxis allowDecimals={false} />
                      <Tooltip />
                      <Bar dataKey="count" fill="#0f3d6e" radius={[6, 6, 0, 0]} />
                    </BarChart>
                  </ResponsiveContainer>
                </Box>
              </CardContent>
            </Card>
          </Grid>

          <Grid size={{ xs: 12, md: 5 }}>
            <Card>
              <CardContent>
                <Typography variant="h3" gutterBottom>
                  Payment Status Distribution
                </Typography>
                <Box sx={{ width: '100%', height: 270 }} aria-label="Payment status pie chart">
                  <ResponsiveContainer>
                    <PieChart>
                      <Pie data={paymentChart} dataKey="value" nameKey="name" outerRadius={85} label>
                        {paymentChart.map((_, idx) => (
                          <Cell key={idx} fill={PIE_COLORS[idx % PIE_COLORS.length]} />
                        ))}
                      </Pie>
                      <Tooltip />
                      <Legend />
                    </PieChart>
                  </ResponsiveContainer>
                </Box>
              </CardContent>
            </Card>
          </Grid>
        </Grid>

        <Card>
          <CardContent>
            <Typography variant="h3" gutterBottom>
              Recent Detected Security Events
            </Typography>
            <div tabIndex={0} role="region" aria-label="Recent security events table" className="responsive-table-wrapper">
              <Table size="small">
                <caption className="visually-hidden">Recent security events detected by the backend</caption>
                <TableHead>
                  <TableRow>
                    <TableCell scope="col">Ref</TableCell>
                    <TableCell scope="col">Event Type</TableCell>
                    <TableCell scope="col">Severity</TableCell>
                    <TableCell scope="col">Actor</TableCell>
                    <TableCell scope="col">Endpoint</TableCell>
                    <TableCell scope="col">HTTP</TableCell>
                    <TableCell scope="col">Result</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {d.recentSecurityEvents.length === 0 ? (
                    <TableRow>
                      <TableCell colSpan={7}>No security events recorded yet. Run scenarios in Security Attack &amp; Defense Lab.</TableCell>
                    </TableRow>
                  ) : (
                    d.recentSecurityEvents.map((ev) => (
                      <TableRow key={ev.id}>
                        <TableCell>{ev.eventReference}</TableCell>
                        <TableCell>{ev.eventType}</TableCell>
                        <TableCell>
                          <Chip
                            size="small"
                            label={ev.severity}
                            color={ev.severity === 'CRITICAL' || ev.severity === 'HIGH' ? 'error' : 'warning'}
                          />
                        </TableCell>
                        <TableCell>{ev.userCode || 'ANONYMOUS'}</TableCell>
                        <TableCell>{ev.endpoint}</TableCell>
                        <TableCell>{ev.httpStatus}</TableCell>
                        <TableCell>
                          <Chip size="small" label={ev.detectionResult} color="success" variant="outlined" />
                        </TableCell>
                      </TableRow>
                    ))
                  )}
                </TableBody>
              </Table>
            </div>
          </CardContent>
        </Card>
      </Stack>
    );
  }

  if (custQuery.isLoading) return <CircularProgress aria-label="Loading customer dashboard" />;
  const c = custQuery.data;
  if (!c) return <Alert severity="error">Unable to load customer dashboard.</Alert>;

  return (
    <Stack spacing={3}>
      <Alert severity="success">
        Signed in as <strong>{user?.fullName}</strong> ({user?.userCode}). Server-side BOLA ownership enforcement ensures you can only view your own orders, payments, and privacy records.
      </Alert>
      <Grid container spacing={2}>
        {[
          { label: 'Available Services', value: c.availableProductsCount, color: '#0f3d6e' },
          { label: 'My Orders', value: c.totalOrders, color: '#0d766e' },
          { label: 'Successful Payments', value: c.successfulPayments, color: '#15803d' },
          { label: 'Pending Payments', value: c.pendingPayments, color: '#b45309' },
        ].map((card) => (
          <Grid key={card.label} size={{ xs: 6, md: 3 }}>
            <Card sx={{ borderTop: `4px solid ${card.color}` }}>
              <CardContent>
                <Typography variant="body2" color="text.secondary">
                  {card.label}
                </Typography>
                <Typography variant="h2" sx={{ mt: 0.5, fontSize: '1.8rem' }}>
                  {card.value}
                </Typography>
              </CardContent>
            </Card>
          </Grid>
        ))}
      </Grid>

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>
            My Recent Security Notifications
          </Typography>
          <div tabIndex={0} role="region" aria-label="Customer security notifications" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Customer security notifications</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Event ID</TableCell>
                  <TableCell scope="col">Type</TableCell>
                  <TableCell scope="col">Endpoint</TableCell>
                  <TableCell scope="col">Status</TableCell>
                  <TableCell scope="col">Details</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {c.recentSecurityNotifications.length === 0 ? (
                  <TableRow>
                    <TableCell colSpan={5}>No security alerts on your account.</TableCell>
                  </TableRow>
                ) : (
                  c.recentSecurityNotifications.map((ev) => (
                    <TableRow key={ev.id}>
                      <TableCell>{ev.eventReference}</TableCell>
                      <TableCell>{ev.eventType}</TableCell>
                      <TableCell>{ev.endpoint}</TableCell>
                      <TableCell>{ev.httpStatus}</TableCell>
                      <TableCell>{ev.details}</TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>
    </Stack>
  );
};
