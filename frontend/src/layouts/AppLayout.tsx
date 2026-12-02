import React, { useState } from 'react';
import {
  AppBar,
  Box,
  Chip,
  Divider,
  Drawer,
  IconButton,
  List,
  ListItem,
  ListItemButton,
  ListItemIcon,
  ListItemText,
  Toolbar,
  Typography,
  Button,
  Alert,
} from '@mui/material';
import MenuIcon from '@mui/icons-material/Menu';
import DashboardIcon from '@mui/icons-material/Dashboard';
import PeopleIcon from '@mui/icons-material/People';
import Inventory2Icon from '@mui/icons-material/Inventory2';
import ReceiptLongIcon from '@mui/icons-material/ReceiptLong';
import PaymentsIcon from '@mui/icons-material/Payments';
import SecurityIcon from '@mui/icons-material/Security';
import PrivacyTipIcon from '@mui/icons-material/PrivacyTip';
import PolicyIcon from '@mui/icons-material/Policy';
import ApiIcon from '@mui/icons-material/Api';
import SettingsIcon from '@mui/icons-material/Settings';
import AccountCircleIcon from '@mui/icons-material/AccountCircle';
import LogoutIcon from '@mui/icons-material/Logout';
import ShieldIcon from '@mui/icons-material/Shield';
import WebhookIcon from '@mui/icons-material/Webhook';
import { useLocation, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { useAuth } from '../auth/AuthContext';
import { apiClient } from '../api/client';

const DRAWER_WIDTH = 264;

interface NavItem {
  label: string;
  path: string;
  icon: React.ReactNode;
  adminOnly?: boolean;
}

const NAV_ITEMS: NavItem[] = [
  { label: 'Dashboard', path: '/', icon: <DashboardIcon /> },
  { label: 'Customers', path: '/customers', icon: <PeopleIcon />, adminOnly: true },
  { label: 'Products & Pricing', path: '/products', icon: <Inventory2Icon /> },
  { label: 'Orders', path: '/orders', icon: <ReceiptLongIcon /> },
  { label: 'Payments', path: '/payments', icon: <PaymentsIcon /> },
  { label: 'UPPCL, Webhooks & Taxes', path: '/integrations', icon: <WebhookIcon /> },
  { label: 'Security Attack & Defense Lab', path: '/security-lab', icon: <SecurityIcon /> },
  { label: 'DPDP & Privacy', path: '/dpdp', icon: <PrivacyTipIcon /> },
  { label: 'Audit Logs', path: '/audit', icon: <PolicyIcon /> },
  { label: 'API Documentation', path: '/api-docs', icon: <ApiIcon /> },
  { label: 'System Configuration', path: '/system-config', icon: <SettingsIcon /> },
  { label: 'Profile & Session', path: '/profile', icon: <AccountCircleIcon /> },
];

export const AppLayout: React.FC<{ title: string; children: React.ReactNode }> = ({ title, children }) => {
  const { user, isAdmin, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [mobileOpen, setMobileOpen] = useState(false);

  const { data: sysConfig } = useQuery({
    queryKey: ['system-config-banner'],
    queryFn: async () => (await apiClient.get<{ vulnerableLabEnabled: boolean }>('/system/config')).data,
    staleTime: 60_000,
  });

  React.useEffect(() => {
    document.title = `${title} | SecurePay Integrity Lab`;
  }, [title]);

  const visibleItems = NAV_ITEMS.filter((item) => !item.adminOnly || isAdmin);

  const drawerContent = (
    <Box sx={{ display: 'flex', flexDirection: 'column', height: '100%' }}>
      <Box sx={{ p: 2.5, display: 'flex', alignItems: 'center', gap: 1.5, bgcolor: 'primary.dark', color: '#fff' }}>
        <ShieldIcon aria-hidden="true" sx={{ fontSize: 30, color: '#38bdf8' }} />
        <Box>
          <Typography variant="subtitle1" fontWeight={700} lineHeight={1.2}>
            SecurePay Integrity Lab
          </Typography>
          <Typography variant="caption" sx={{ color: '#cbd5e1' }}>
            {isAdmin ? 'Administrator Console' : 'Customer Portal'}
          </Typography>
        </Box>
      </Box>
      <Divider />
      <Box component="nav" aria-label="Primary" sx={{ flexGrow: 1, overflowY: 'auto', py: 1 }}>
        <List>
          {visibleItems.map((item) => {
            const selected = location.pathname === item.path;
            return (
              <ListItem key={item.path} disablePadding sx={{ px: 1 }}>
                <ListItemButton
                  selected={selected}
                  onClick={() => {
                    navigate(item.path);
                    setMobileOpen(false);
                  }}
                  sx={{ borderRadius: 2, mb: 0.5 }}
                >
                  <ListItemIcon sx={{ minWidth: 38, color: selected ? 'primary.main' : 'text.secondary' }}>
                    {item.icon}
                  </ListItemIcon>
                  <ListItemText primary={item.label} primaryTypographyProps={{ fontSize: '0.9rem', fontWeight: selected ? 700 : 500 }} />
                </ListItemButton>
              </ListItem>
            );
          })}
        </List>
      </Box>
      <Divider />
      <Box sx={{ p: 2, bgcolor: '#f8fafc' }}>
        <Typography variant="caption" color="text.secondary" display="block">
          Authenticated Principal
        </Typography>
        <Typography variant="body2" fontWeight={700}>
          {user?.userCode} ({user?.roles.join(', ')})
        </Typography>
        <Typography variant="caption" color="text.secondary" display="block" noWrap>
          {user?.email}
        </Typography>
        <Button
          fullWidth
          variant="outlined"
          color="error"
          size="small"
          startIcon={<LogoutIcon />}
          sx={{ mt: 1.5 }}
          onClick={async () => {
            await logout();
            navigate('/login');
          }}
        >
          Sign Out
        </Button>
      </Box>
    </Box>
  );

  return (
    <Box sx={{ display: 'flex', minHeight: '100vh', bgcolor: 'background.default' }}>
      <a href="#main-heading" className="skip-link visually-hidden">
        Skip to main content
      </a>

      <AppBar
        position="fixed"
        color="inherit"
        elevation={0}
        sx={{
          width: { md: `calc(100% - ${DRAWER_WIDTH}px)` },
          ml: { md: `${DRAWER_WIDTH}px` },
          borderBottom: '1px solid #e2e8f0',
          bgcolor: '#ffffff',
        }}
      >
        <Toolbar>
          <IconButton
            aria-label="Open navigation menu"
            edge="start"
            onClick={() => setMobileOpen(!mobileOpen)}
            sx={{ mr: 2, display: { md: 'none' } }}
          >
            <MenuIcon />
          </IconButton>
          <Typography variant="h6" component="div" sx={{ flexGrow: 1, fontWeight: 700, color: 'text.primary' }}>
            {title}
          </Typography>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1 }}>
            <Chip
              label={user?.roles.includes('ADMIN') ? 'ROLE: ADMIN' : 'ROLE: CUSTOMER'}
              color={isAdmin ? 'primary' : 'secondary'}
              size="small"
              sx={{ fontWeight: 700 }}
            />
            <Chip label={`ID: ${user?.userCode}`} variant="outlined" size="small" />
          </Box>
        </Toolbar>
      </AppBar>

      <Box component="aside" sx={{ width: { md: DRAWER_WIDTH }, flexShrink: { md: 0 } }}>
        <Drawer
          variant="temporary"
          open={mobileOpen}
          onClose={() => setMobileOpen(false)}
          ModalProps={{ keepMounted: true }}
          sx={{ display: { xs: 'block', md: 'none' }, '& .MuiDrawer-paper': { width: DRAWER_WIDTH } }}
        >
          {drawerContent}
        </Drawer>
        <Drawer
          variant="permanent"
          open
          sx={{ display: { xs: 'none', md: 'block' }, '& .MuiDrawer-paper': { width: DRAWER_WIDTH, borderRight: '1px solid #e2e8f0' } }}
        >
          {drawerContent}
        </Drawer>
      </Box>

      <Box component="main" sx={{ flexGrow: 1, p: { xs: 2, md: 3 }, mt: 8, width: { md: `calc(100% - ${DRAWER_WIDTH}px)` } }}>
        {sysConfig?.vulnerableLabEnabled && (
          <Alert severity="warning" sx={{ mb: 2, fontWeight: 600 }}>
            LOCAL DEMO WARNING: Isolated Vulnerable Lab (/api/lab-vulnerable/**) is enabled for side-by-side comparison using synthetic data only. Disabled automatically in production.
          </Alert>
        )}
        {user?.mustChangePassword && (
          <Alert severity="info" sx={{ mb: 2 }}>
            Demo Credential Notice: Please change your default password before production use via Profile &amp; Session.
          </Alert>
        )}
        <Typography id="main-heading" tabIndex={-1} variant="h1" sx={{ mb: 2.5 }}>
          {title}
        </Typography>
        {children}
      </Box>
    </Box>
  );
};
