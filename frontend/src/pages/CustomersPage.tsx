import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  MenuItem,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
} from '@mui/material';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient, extractApiError } from '../api/client';
import type { PageResponse, UserRecord } from '../types/api';
import { AccessibleModal } from '../components/AccessibleModal';

export const CustomersPage: React.FC = () => {
  const qc = useQueryClient();
  const [createOpen, setCreateOpen] = useState(false);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);
  const [form, setForm] = useState({ email: '', password: '', fullName: '', phone: '', address: '', role: 'CUSTOMER' });

  const { data } = useQuery({
    queryKey: ['admin-users'],
    queryFn: async () => (await apiClient.get<PageResponse<UserRecord>>('/admin/users?size=50')).data,
  });

  const createMutation = useMutation({
    mutationFn: async () => (await apiClient.post('/admin/users', form)).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['admin-users'] });
      setCreateOpen(false);
      setForm({ email: '', password: '', fullName: '', phone: '', address: '', role: 'CUSTOMER' });
      setFeedback({ type: 'success', text: 'User created securely with BCrypt password hashing.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const toggleStatus = useMutation({
    mutationFn: async ({ id, active }: { id: string; active: boolean }) =>
      (await apiClient.patch(`/admin/users/${id}/status`, { active })).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['admin-users'] });
      setFeedback({ type: 'success', text: 'User account status updated.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const unlockMutation = useMutation({
    mutationFn: async (id: string) => (await apiClient.post(`/admin/users/${id}/unlock`)).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['admin-users'] });
      setFeedback({ type: 'success', text: 'User account unlocked.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  return (
    <Stack spacing={2.5}>
      {feedback && <Alert severity={feedback.type} onClose={() => setFeedback(null)}>{feedback.text}</Alert>}
      <Box sx={{ display: 'flex', justifyContent: 'flex-end' }}>
        <Button variant="contained" onClick={() => setCreateOpen(true)}>
          Create Customer / User
        </Button>
      </Box>

      <Card>
        <CardContent>
          <div tabIndex={0} role="region" aria-label="Registered users table" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Registered customers and administrators</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">User ID</TableCell>
                  <TableCell scope="col">Full Name</TableCell>
                  <TableCell scope="col">Email</TableCell>
                  <TableCell scope="col">Role</TableCell>
                  <TableCell scope="col">Status</TableCell>
                  <TableCell scope="col">Failed Logins</TableCell>
                  <TableCell scope="col">Actions</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {(data?.content || []).map((u) => (
                  <TableRow key={u.id}>
                    <TableCell><strong>{u.userCode}</strong></TableCell>
                    <TableCell>{u.fullName}</TableCell>
                    <TableCell>{u.email}</TableCell>
                    <TableCell>
                      {u.roles.map((r) => (
                        <Chip key={r} size="small" label={r} color={r === 'ADMIN' ? 'primary' : 'default'} sx={{ mr: 0.5 }} />
                      ))}
                    </TableCell>
                    <TableCell>
                      <Chip size="small" label={u.active ? 'ACTIVE' : 'INACTIVE'} color={u.active ? 'success' : 'error'} />
                    </TableCell>
                    <TableCell>{u.failedLoginAttempts}</TableCell>
                    <TableCell>
                      <Stack direction="row" spacing={1}>
                        <Button
                          size="small"
                          variant="outlined"
                          color={u.active ? 'warning' : 'success'}
                          onClick={() => toggleStatus.mutate({ id: u.id, active: !u.active })}
                        >
                          {u.active ? 'Deactivate' : 'Activate'}
                        </Button>
                        {u.lockedUntil && (
                          <Button size="small" variant="outlined" onClick={() => unlockMutation.mutate(u.id)}>
                            Unlock
                          </Button>
                        )}
                      </Stack>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>

      <AccessibleModal open={createOpen} title="Create New User" onClose={() => setCreateOpen(false)}>
        <Box
          component="form"
          onSubmit={(e) => {
            e.preventDefault();
            createMutation.mutate();
          }}
        >
          <Stack spacing={2}>
            <TextField label="Full Name" required fullWidth value={form.fullName} onChange={(e) => setForm({ ...form, fullName: e.target.value })} />
            <TextField label="Email" type="email" required fullWidth value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} />
            <TextField
              label="Temporary Password (min 10 chars)"
              type="password"
              required
              fullWidth
              value={form.password}
              onChange={(e) => setForm({ ...form, password: e.target.value })}
            />
            <TextField label="Phone" fullWidth value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} />
            <TextField label="Address" fullWidth value={form.address} onChange={(e) => setForm({ ...form, address: e.target.value })} />
            <TextField select label="Role" fullWidth value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}>
              <MenuItem value="CUSTOMER">CUSTOMER</MenuItem>
              <MenuItem value="ADMIN">ADMIN</MenuItem>
            </TextField>
            <Stack direction="row" spacing={1} justifyContent="flex-end">
              <Button type="button" onClick={() => setCreateOpen(false)}>Cancel</Button>
              <Button type="submit" variant="contained" disabled={createMutation.isPending}>Create User</Button>
            </Stack>
          </Stack>
        </Box>
      </AccessibleModal>
    </Stack>
  );
};
