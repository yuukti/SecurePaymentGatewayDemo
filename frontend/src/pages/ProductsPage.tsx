import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient, extractApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { PricingHistory, Product } from '../types/api';
import { AccessibleModal } from '../components/AccessibleModal';

export const ProductsPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const qc = useQueryClient();
  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Product | null>(null);
  const [historyProduct, setHistoryProduct] = useState<Product | null>(null);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);
  const [form, setForm] = useState({ productCode: '', name: '', description: '', basePrice: '500.00', gstPercentage: '18.00', changeReason: '' });

  const { data: products = [] } = useQuery({
    queryKey: ['products', isAdmin],
    queryFn: async () => (await apiClient.get<Product[]>(`/products?includeInactive=${isAdmin}`)).data,
  });

  const historyQuery = useQuery({
    queryKey: ['pricing-history', historyProduct?.id],
    queryFn: async () => (await apiClient.get<PricingHistory[]>(`/products/${historyProduct?.id}/pricing-history`)).data,
    enabled: Boolean(historyProduct && isAdmin),
  });

  const saveMutation = useMutation({
    mutationFn: async () => {
      if (editing) {
        return (
          await apiClient.put(`/products/${editing.id}`, {
            name: form.name,
            description: form.description,
            basePrice: Number(form.basePrice),
            gstPercentage: Number(form.gstPercentage),
            changeReason: form.changeReason || 'Admin pricing adjustment',
          })
        ).data;
      }
      return (
        await apiClient.post('/products', {
          productCode: form.productCode,
          name: form.name,
          description: form.description,
          basePrice: Number(form.basePrice),
          gstPercentage: Number(form.gstPercentage),
        })
      ).data;
    },
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['products'] });
      setModalOpen(false);
      setEditing(null);
      setFeedback({ type: 'success', text: 'Product saved. Pricing changes are audited in pricing_history.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const toggleActive = useMutation({
    mutationFn: async ({ id, active }: { id: string; active: boolean }) =>
      (await apiClient.patch(`/products/${id}/status`, { active })).data,
    onSuccess: () => qc.invalidateQueries({ queryKey: ['products'] }),
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const openCreate = () => {
    setEditing(null);
    setForm({ productCode: '', name: '', description: '', basePrice: '1000.00', gstPercentage: '18.00', changeReason: '' });
    setModalOpen(true);
  };

  const openEdit = (p: Product) => {
    setEditing(p);
    setForm({
      productCode: p.productCode,
      name: p.name,
      description: p.description,
      basePrice: p.basePrice.toFixed(2),
      gstPercentage: p.gstPercentage.toFixed(2),
      changeReason: '',
    });
    setModalOpen(true);
  };

  return (
    <Stack spacing={2.5}>
      {feedback && <Alert severity={feedback.type} onClose={() => setFeedback(null)}>{feedback.text}</Alert>}
      <Alert severity="info">
        Prices are stored as exact decimal values (NUMERIC(12,2) / Java BigDecimal). Orders capture an immutable pricing snapshot so future price edits never retroactively mutate existing orders.
      </Alert>

      {isAdmin && (
        <Box sx={{ display: 'flex', justifyContent: 'flex-end' }}>
          <Button variant="contained" onClick={openCreate}>
            Add Product
          </Button>
        </Box>
      )}

      <Card>
        <CardContent>
          <div tabIndex={0} role="region" aria-label="Products catalog table" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Authoritative server-side product catalog</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Code</TableCell>
                  <TableCell scope="col">Product Name</TableCell>
                  <TableCell scope="col">Base Price (INR)</TableCell>
                  <TableCell scope="col">GST %</TableCell>
                  <TableCell scope="col">Total w/ GST</TableCell>
                  <TableCell scope="col">Status</TableCell>
                  {isAdmin && <TableCell scope="col">Admin Actions</TableCell>}
                </TableRow>
              </TableHead>
              <TableBody>
                {products.map((p) => {
                  const total = (p.basePrice * (1 + p.gstPercentage / 100)).toFixed(2);
                  return (
                    <TableRow key={p.id}>
                      <TableCell><strong>{p.productCode}</strong></TableCell>
                      <TableCell>
                        <Typography variant="body2" fontWeight={600}>{p.name}</Typography>
                        <Typography variant="caption" color="text.secondary">{p.description}</Typography>
                      </TableCell>
                      <TableCell>₹{p.basePrice.toFixed(2)}</TableCell>
                      <TableCell>{p.gstPercentage.toFixed(2)}%</TableCell>
                      <TableCell><strong>₹{total}</strong></TableCell>
                      <TableCell>
                        <Chip size="small" label={p.active ? 'ACTIVE' : 'DISABLED'} color={p.active ? 'success' : 'default'} />
                      </TableCell>
                      {isAdmin && (
                        <TableCell>
                          <Stack direction="row" spacing={1}>
                            <Button size="small" variant="outlined" onClick={() => openEdit(p)}>Edit</Button>
                            <Button size="small" variant="outlined" onClick={() => setHistoryProduct(p)}>History</Button>
                            <Button
                              size="small"
                              variant="outlined"
                              color={p.active ? 'warning' : 'success'}
                              onClick={() => toggleActive.mutate({ id: p.id, active: !p.active })}
                            >
                              {p.active ? 'Disable' : 'Enable'}
                            </Button>
                          </Stack>
                        </TableCell>
                      )}
                    </TableRow>
                  );
                })}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>

      <AccessibleModal open={modalOpen} title={editing ? `Edit ${editing.productCode}` : 'Create Product'} onClose={() => setModalOpen(false)}>
        <Box
          component="form"
          onSubmit={(e) => {
            e.preventDefault();
            saveMutation.mutate();
          }}
        >
          <Stack spacing={2}>
            {!editing && (
              <TextField label="Product Code" required fullWidth value={form.productCode} onChange={(e) => setForm({ ...form, productCode: e.target.value })} />
            )}
            <TextField label="Product Name" required fullWidth value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} />
            <TextField label="Description" required fullWidth multiline rows={2} value={form.description} onChange={(e) => setForm({ ...form, description: e.target.value })} />
            <TextField label="Base Price (INR)" type="number" inputProps={{ step: '0.01', min: '0.01' }} required fullWidth value={form.basePrice} onChange={(e) => setForm({ ...form, basePrice: e.target.value })} />
            <TextField label="GST Percentage (%)" type="number" inputProps={{ step: '0.01', min: '0', max: '100' }} required fullWidth value={form.gstPercentage} onChange={(e) => setForm({ ...form, gstPercentage: e.target.value })} />
            {editing && (
              <TextField label="Pricing Change Reason" fullWidth value={form.changeReason} onChange={(e) => setForm({ ...form, changeReason: e.target.value })} />
            )}
            <Stack direction="row" spacing={1} justifyContent="flex-end">
              <Button type="button" onClick={() => setModalOpen(false)}>Cancel</Button>
              <Button type="submit" variant="contained" disabled={saveMutation.isPending}>Save Product</Button>
            </Stack>
          </Stack>
        </Box>
      </AccessibleModal>

      <AccessibleModal open={Boolean(historyProduct)} title={`Pricing History: ${historyProduct?.name || ''}`} onClose={() => setHistoryProduct(null)}>
        <Table size="small">
          <TableHead>
            <TableRow>
              <TableCell scope="col">Date (UTC)</TableCell>
              <TableCell scope="col">Old Price</TableCell>
              <TableCell scope="col">New Price</TableCell>
              <TableCell scope="col">GST</TableCell>
              <TableCell scope="col">Reason</TableCell>
            </TableRow>
          </TableHead>
          <TableBody>
            {(historyQuery.data || []).length === 0 ? (
              <TableRow><TableCell colSpan={5}>No price changes recorded yet.</TableCell></TableRow>
            ) : (
              (historyQuery.data || []).map((h) => (
                <TableRow key={h.id}>
                  <TableCell>{new Date(h.createdAt).toLocaleString()}</TableCell>
                  <TableCell>₹{h.oldPrice.toFixed(2)}</TableCell>
                  <TableCell>₹{h.newPrice.toFixed(2)}</TableCell>
                  <TableCell>{h.oldGstPercentage}% -&gt; {h.newGstPercentage}%</TableCell>
                  <TableCell>{h.changeReason}</TableCell>
                </TableRow>
              ))
            )}
          </TableBody>
        </Table>
      </AccessibleModal>
    </Stack>
  );
};
