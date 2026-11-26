import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Grid2 as Grid,
  MenuItem,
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
import { useNavigate } from 'react-router-dom';
import { apiClient, extractApiError } from '../api/client';
import type { OrderRecord, PageResponse, Product } from '../types/api';

export const OrdersPage: React.FC = () => {
  const qc = useQueryClient();
  const navigate = useNavigate();
  const [selectedProductId, setSelectedProductId] = useState('');
  const [quantity, setQuantity] = useState(1);
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const { data: products = [] } = useQuery({
    queryKey: ['active-products'],
    queryFn: async () => (await apiClient.get<Product[]>('/products')).data,
  });

  const { data: ordersPage } = useQuery({
    queryKey: ['orders'],
    queryFn: async () => (await apiClient.get<PageResponse<OrderRecord>>('/orders?size=50')).data,
  });

  const selectedProduct = products.find((p) => p.id === selectedProductId) || products[0];
  const previewSubtotal = selectedProduct ? selectedProduct.basePrice * quantity : 0;
  const previewGst = selectedProduct ? (previewSubtotal * selectedProduct.gstPercentage) / 100 : 0;
  const previewTotal = previewSubtotal + previewGst;

  const createOrderMutation = useMutation({
    mutationFn: async () => {
      if (!selectedProduct) throw new Error('Select a product');
      return (await apiClient.post('/orders', { productId: selectedProduct.id, quantity })).data;
    },
    onSuccess: (res) => {
      qc.invalidateQueries({ queryKey: ['orders'] });
      setFeedback({
        type: 'success',
        text: `Order ${res.order.orderReference} created! Backend calculated INR ${res.order.totalAmount.toFixed(2)} (Base ₹${res.order.subtotalAmount.toFixed(2)} + GST ₹${res.order.gstAmount.toFixed(2)}).`,
      });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  return (
    <Stack spacing={3}>
      {feedback && <Alert severity={feedback.type} onClose={() => setFeedback(null)}>{feedback.text}</Alert>}

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>
            Create New Order (Server-Authoritative Pricing)
          </Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
            The preview below is display-only. The backend fetches pricing and GST directly from PostgreSQL and stores an immutable order snapshot.
          </Typography>
          <Grid container spacing={2} alignItems="center">
            <Grid size={{ xs: 12, md: 5 }}>
              <TextField
                select
                fullWidth
                label="Select Service / Product"
                value={selectedProduct?.id || ''}
                onChange={(e) => setSelectedProductId(e.target.value)}
              >
                {products.map((p) => (
                  <MenuItem key={p.id} value={p.id}>
                    {p.name} — ₹{p.basePrice.toFixed(2)} + {p.gstPercentage}% GST
                  </MenuItem>
                ))}
              </TextField>
            </Grid>
            <Grid size={{ xs: 6, md: 2 }}>
              <TextField
                label="Quantity"
                type="number"
                fullWidth
                inputProps={{ min: 1, max: 100 }}
                value={quantity}
                onChange={(e) => setQuantity(Math.max(1, Number(e.target.value) || 1))}
              />
            </Grid>
            <Grid size={{ xs: 6, md: 3 }}>
              <Box sx={{ p: 1.5, bgcolor: '#f8fafc', borderRadius: 2, border: '1px solid #e2e8f0' }}>
                <Typography variant="caption" display="block" color="text.secondary">
                  Display Preview: Base ₹{previewSubtotal.toFixed(2)} + GST ₹{previewGst.toFixed(2)}
                </Typography>
                <Typography variant="subtitle1" fontWeight={700} data-testid="order-preview-total">
                  Total: ₹{previewTotal.toFixed(2)}
                </Typography>
              </Box>
            </Grid>
            <Grid size={{ xs: 12, md: 2 }}>
              <Button
                fullWidth
                variant="contained"
                size="large"
                disabled={!selectedProduct || createOrderMutation.isPending}
                onClick={() => createOrderMutation.mutate()}
              >
                Create Order
              </Button>
            </Grid>
          </Grid>
        </CardContent>
      </Card>

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>
            Order History
          </Typography>
          <div tabIndex={0} role="region" aria-label="Order history table" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Customer orders with immutable server-side GST snapshots</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Order Ref</TableCell>
                  <TableCell scope="col">Customer</TableCell>
                  <TableCell scope="col">Product Snapshot</TableCell>
                  <TableCell scope="col">Subtotal</TableCell>
                  <TableCell scope="col">GST</TableCell>
                  <TableCell scope="col">Authoritative Total</TableCell>
                  <TableCell scope="col">Status</TableCell>
                  <TableCell scope="col">Action</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {(ordersPage?.content || []).length === 0 ? (
                  <TableRow><TableCell colSpan={8}>No orders placed yet.</TableCell></TableRow>
                ) : (
                  (ordersPage?.content || []).map((o) => (
                    <TableRow key={o.id}>
                      <TableCell><strong>{o.orderReference}</strong></TableCell>
                      <TableCell>{o.customerCode}</TableCell>
                      <TableCell>
                        {o.items.map((it) => `${it.productNameSnapshot} x${it.quantity}`).join(', ')}
                      </TableCell>
                      <TableCell>₹{o.subtotalAmount.toFixed(2)}</TableCell>
                      <TableCell>₹{o.gstAmount.toFixed(2)}</TableCell>
                      <TableCell><strong>₹{o.totalAmount.toFixed(2)}</strong></TableCell>
                      <TableCell>
                        <Chip
                          size="small"
                          label={o.status}
                          color={o.status === 'PAID' ? 'success' : o.status === 'FAILED' ? 'error' : 'warning'}
                        />
                      </TableCell>
                      <TableCell>
                        {o.status !== 'PAID' && o.status !== 'REFUNDED' && (
                          <Button
                            size="small"
                            variant="contained"
                            color="secondary"
                            onClick={() => navigate(`/payments?orderRef=${o.orderReference}`)}
                          >
                            Pay ₹{o.totalAmount.toFixed(2)}
                          </Button>
                        )}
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
};
