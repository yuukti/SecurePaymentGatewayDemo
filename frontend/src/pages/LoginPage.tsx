import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Divider,
  IconButton,
  InputAdornment,
  Stack,
  TextField,
  Typography,
} from '@mui/material';
import ShieldIcon from '@mui/icons-material/Shield';
import VisibilityIcon from '@mui/icons-material/Visibility';
import VisibilityOffIcon from '@mui/icons-material/VisibilityOff';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { z } from 'zod';
import { useNavigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { apiClient, extractApiError } from '../api/client';
import { AccessibleModal } from '../components/AccessibleModal';

const loginSchema = z.object({
  email: z.string().email('Enter a valid email address'),
  password: z.string().min(6, 'Password is required'),
});

type LoginForm = z.infer<typeof loginSchema>;

export const LoginPage: React.FC = () => {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [showPassword, setShowPassword] = useState(false);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [forgotOpen, setForgotOpen] = useState(false);
  const [forgotEmail, setForgotEmail] = useState('');
  const [forgotStatus, setForgotStatus] = useState<string | null>(null);

  React.useEffect(() => {
    document.title = 'Sign In | SecurePay Integrity Lab';
  }, []);

  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors },
  } = useForm<LoginForm>({
    resolver: zodResolver(loginSchema),
    mode: 'onBlur',
    reValidateMode: 'onChange',
  });

  const onSubmit = async (data: LoginForm) => {
    setErrorMsg(null);
    setSubmitting(true);
    try {
      await login(data.email, data.password);
      navigate('/');
    } catch (err) {
      setErrorMsg(extractApiError(err));
    } finally {
      setSubmitting(false);
    }
  };

  const submitForgot = async (e: React.FormEvent) => {
    e.preventDefault();
    try {
      const res = await apiClient.post<{ message: string }>('/auth/forgot-password', { email: forgotEmail });
      setForgotStatus(res.data.message);
    } catch (err) {
      setForgotStatus(extractApiError(err));
    }
  };

  return (
    <Box
      component="main"
      sx={{
        minHeight: '100vh',
        display: 'flex',
        alignItems: 'center',
        justifyContent: 'center',
        p: 2,
        background: 'linear-gradient(135deg, #09284b 0%, #0f3d6e 55%, #0d766e 100%)',
      }}
    >
      <Card sx={{ maxWidth: 460, width: '100%', boxShadow: 8 }}>
        <CardContent sx={{ p: 4 }}>
          <Stack spacing={2.5}>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5 }}>
              <ShieldIcon aria-hidden="true" sx={{ fontSize: 40, color: 'primary.main' }} />
              <Box>
                <Typography variant="h1" sx={{ fontSize: '1.45rem' }}>
                  SecurePay Integrity Lab
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  Payment Integrity, Identity Protection, DPDP &amp; VAPT Platform
                </Typography>
              </Box>
            </Box>

            <Alert severity="info" role="status">
              TLS 1.3 + RS256 JWT + Server-Authoritative Payment Engine. Browser values are never trusted.
            </Alert>

            {errorMsg && (
              <Alert severity="error" role="alert">
                {errorMsg}
              </Alert>
            )}

            <Box component="form" onSubmit={handleSubmit(onSubmit)} noValidate>
              <Stack spacing={2}>
                <TextField
                  label="Email address"
                  type="email"
                  fullWidth
                  required
                  autoComplete="username"
                  error={Boolean(errors.email)}
                  helperText={errors.email?.message}
                  {...register('email')}
                />

                <TextField
                  label="Password"
                  type={showPassword ? 'text' : 'password'}
                  fullWidth
                  required
                  autoComplete="current-password"
                  error={Boolean(errors.password)}
                  helperText={errors.password?.message}
                  InputProps={{
                    endAdornment: (
                      <InputAdornment position="end">
                        <IconButton
                          type="button"
                          aria-label={showPassword ? 'Hide password' : 'Show password'}
                          aria-pressed={showPassword}
                          onClick={() => setShowPassword((prev) => !prev)}
                          edge="end"
                        >
                          {showPassword ? <VisibilityOffIcon /> : <VisibilityIcon />}
                        </IconButton>
                      </InputAdornment>
                    ),
                  }}
                  {...register('password')}
                />

                <Button type="submit" variant="contained" size="large" fullWidth disabled={submitting}>
                  {submitting ? 'Signing in...' : 'Sign In'}
                </Button>

                <Button type="button" variant="text" size="small" onClick={() => setForgotOpen(true)}>
                  Forgot password?
                </Button>
              </Stack>
            </Box>

            <Divider>
              <Chip label="Local Demo Accounts" size="small" />
            </Divider>

            <Stack direction="row" spacing={1}>
              <Button
                type="button"
                variant="outlined"
                size="small"
                fullWidth
                onClick={() => {
                  setValue('email', 'admin@securepay.demo');
                  setValue('password', 'Admin@12345');
                }}
              >
                Fill Admin Demo
              </Button>
              <Button
                type="button"
                variant="outlined"
                color="secondary"
                size="small"
                fullWidth
                onClick={() => {
                  setValue('email', 'customer@securepay.demo');
                  setValue('password', 'Customer@12345');
                }}
              >
                Fill Customer Demo
              </Button>
            </Stack>
          </Stack>
        </CardContent>
      </Card>

      <AccessibleModal open={forgotOpen} title="Password Reset Request" onClose={() => setForgotOpen(false)}>
        <Box component="form" onSubmit={submitForgot}>
          <Stack spacing={2}>
            <Typography variant="body2" color="text.secondary">
              Enter your registered email. For security, this endpoint prevents account enumeration.
            </Typography>
            <TextField
              label="Account Email"
              type="email"
              required
              fullWidth
              value={forgotEmail}
              onChange={(e) => setForgotEmail(e.target.value)}
            />
            {forgotStatus && <Alert severity="info">{forgotStatus}</Alert>}
            <Stack direction="row" spacing={1} justifyContent="flex-end">
              <Button type="button" onClick={() => setForgotOpen(false)}>
                Close
              </Button>
              <Button type="submit" variant="contained">
                Submit Reset Request
              </Button>
            </Stack>
          </Stack>
        </Box>
      </AccessibleModal>
    </Box>
  );
};
