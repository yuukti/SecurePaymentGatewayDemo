import React, { useState } from 'react';
import { Alert, Box, Button, Card, CardContent, Grid2 as Grid, Stack, TextField, Typography } from '@mui/material';
import { useQuery, useMutation } from '@tanstack/react-query';
import { apiClient, extractApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { UserRecord } from '../types/api';

export const ProfilePage: React.FC = () => {
  const { user, refreshSession } = useAuth();
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);
  const [fullName, setFullName] = useState('');
  const [phone, setPhone] = useState('');
  const [address, setAddress] = useState('');
  const [pwdForm, setPwdForm] = useState({ currentPassword: '', newPassword: '' });

  useQuery({
    queryKey: ['my-profile'],
    queryFn: async () => {
      const res = (await apiClient.get<UserRecord>('/customers/me')).data;
      setFullName(res.fullName || '');
      setPhone(res.phone || '');
      setAddress(res.address || '');
      return res;
    },
  });

  const updateProfile = useMutation({
    mutationFn: async () => (await apiClient.put('/customers/me', { fullName, phone, address })).data,
    onSuccess: () => {
      refreshSession();
      setFeedback({ type: 'success', text: 'Profile updated securely. Role and Customer ID remain server-locked.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const changePassword = useMutation({
    mutationFn: async () => (await apiClient.post('/auth/change-password', pwdForm)).data,
    onSuccess: () => {
      setPwdForm({ currentPassword: '', newPassword: '' });
      refreshSession();
      setFeedback({ type: 'success', text: 'Password updated with BCrypt and old refresh tokens revoked.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  return (
    <Stack spacing={3}>
      {feedback && <Alert severity={feedback.type} onClose={() => setFeedback(null)}>{feedback.text}</Alert>}

      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Card>
            <CardContent>
              <Typography variant="h3" gutterBottom>Session &amp; Identity Context</Typography>
              <Stack spacing={1} sx={{ mb: 2 }}>
                <Typography variant="body2"><strong>User ID:</strong> {user?.userCode}</Typography>
                <Typography variant="body2"><strong>Email:</strong> {user?.email}</Typography>
                <Typography variant="body2"><strong>Authoritative Roles:</strong> {user?.roles.join(', ')}</Typography>
                <Typography variant="body2"><strong>Access Token Expires (UTC):</strong> {user?.accessTokenExpiresAt}</Typography>
              </Stack>

              <Box
                component="form"
                onSubmit={(e) => {
                  e.preventDefault();
                  updateProfile.mutate();
                }}
              >
                <Stack spacing={2}>
                  <TextField label="Full Name" autoComplete="name" required fullWidth value={fullName} onChange={(e) => setFullName(e.target.value)} />
                  <TextField label="Phone" autoComplete="tel" fullWidth value={phone} onChange={(e) => setPhone(e.target.value)} />
                  <TextField label="Address" autoComplete="street-address" fullWidth multiline rows={2} value={address} onChange={(e) => setAddress(e.target.value)} />
                  <Button type="submit" variant="contained" disabled={updateProfile.isPending}>
                    Save Permitted Profile Fields
                  </Button>
                </Stack>
              </Box>
            </CardContent>
          </Card>
        </Grid>

        <Grid size={{ xs: 12, md: 6 }}>
          <Card>
            <CardContent>
              <Typography variant="h3" gutterBottom>Change Password</Typography>
              <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
                Requires at least 10 characters including uppercase, lowercase, digit, and special character. Revokes all active refresh tokens.
              </Typography>
              <Box
                component="form"
                onSubmit={(e) => {
                  e.preventDefault();
                  changePassword.mutate();
                }}
              >
                <Stack spacing={2}>
                  <TextField
                    label="Current Password"
                    type="password"
                    autoComplete="current-password"
                    required
                    fullWidth
                    value={pwdForm.currentPassword}
                    onChange={(e) => setPwdForm({ ...pwdForm, currentPassword: e.target.value })}
                  />
                  <TextField
                    label="New Strong Password"
                    type="password"
                    autoComplete="new-password"
                    required
                    fullWidth
                    value={pwdForm.newPassword}
                    onChange={(e) => setPwdForm({ ...pwdForm, newPassword: e.target.value })}
                  />
                  <Button type="submit" variant="contained" color="secondary" disabled={changePassword.isPending}>
                    Update Password
                  </Button>
                </Stack>
              </Box>
            </CardContent>
          </Card>
        </Grid>
      </Grid>
    </Stack>
  );
};
