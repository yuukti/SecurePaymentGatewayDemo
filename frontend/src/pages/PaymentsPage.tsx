import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  FormControlLabel,
  Grid2 as Grid,
  MenuItem,
  Stack,
  Switch,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { useSearchParams } from 'react-router-dom';
import { apiClient, extractApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { OrderRecord, PageResponse, PaymentRecord } from '../types/api';
import { AccessibleModal } from '../components/AccessibleModal';

export const PaymentsPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const qc = useQueryClient();
  const [searchParams] = useSearchParams();
  const [orderRef, setOrderRef] = useState(searchParams.get('orderRef') || '');
  const [simulateTamper, setSimulateTamper] = useState(false);
  const [tamperedAmount, setTamperedAmount] = useState('1.00');
  const [feedback, setFeedback] = useState<{ type: 'success' | 'warning' | 'error'; text: string } | null>(null);
  const [receipt, setReceipt] = useState<Record<string, unknown> | null>(null);
  const [refundTarget, setRefundTarget] = useState<PaymentRecord | null>(null);
  const [refundReason, setRefundReason] = useState('Customer requested demonstration refund');

  const { data: ordersPage } = useQuery({
    queryKey: ['orders-for-payment'],
    queryFn: async () => (await apiClient.get<PageResponse<OrderRecord>>('/orders?size=50')).data,
  });

  const { data: paymentsPage } = useQuery({
    queryKey: ['payments'],
    queryFn: async () => (await apiClient.get<PageResponse<PaymentRecord>>('/payments?size=50')).data,
  });

  const unpaidOrders = (ordersPage?.content || []).filter((o) => o.status !== 'PAID' && o.status !== 'REFUNDED');
  const selectedOrder = unpaidOrders.find((o) => o.orderReference === orderRef) || unpaidOrders[0];

  const initiateMutation = useMutation({
    mutationFn: async () => {
      if (!selectedOrder) throw new Error('Create an order first.');
      const idemKey = `ui-${selectedOrder.orderReference}-${Date.now()}`;
      const payload: Record<string, unknown> = { orderReference: selectedOrder.orderReference };
      if (simulateTamper) {
        payload.amount = Number(tamperedAmount);
      }
      return (
        await apiClient.post('/payments/initiate', payload, {
          headers: { 'Idempotency-Key': idemKey },
        })
      ).data;
    },
    onSuccess: (res) => {
      qc.invalidateQueries({ queryKey: ['payments'] });
      qc.invalidateQueries({ queryKey: ['orders-for-payment'] });
      setFeedback({
        type: res.tamperingDetected ? 'warning' : 'success',
        text: `${res.message}${res.securityEventId ? ` (Security Event: ${res.securityEventId})` : ''}`,
      });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const completeTrustedPayment = useMutation({
    mutationFn: async (payment: PaymentRecord) => {
      const authz = (await apiClient.post(`/payments/${payment.paymentReference}/mock-authorize`)).data;
      return (
        await apiClient.post('/payments/verify', {
          paymentReference: payment.paymentReference,
          gatewayOrderId: authz.gatewayOrderId,
          gatewayPaymentId: authz.gatewayPaymentId,
          gatewaySignature: authz.signature,
        })
      ).data;
    },
    onSuccess: (p: PaymentRecord) => {
      qc.invalidateQueries({ queryKey: ['payments'] });
      qc.invalidateQueries({ queryKey: ['orders-for-payment'] });
      setFeedback({ type: 'success', text: `Payment ${p.paymentReference} cryptographically verified (HMAC-SHA256) for ₹${p.authoritativeAmount.toFixed(2)}.` });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const spoofStatusBypass = useMutation({
    mutationFn: async (payment: PaymentRecord) =>
      (
        await apiClient.post('/payments/verify', {
          paymentReference: payment.paymentReference,
          gatewayOrderId: payment.gatewayOrderId,
          status: 'SUCCESS',
          gatewaySignature: '',
        })
      ).data,
    onError: (err) => setFeedback({ type: 'warning', text: `Blocked by backend as expected: ${extractApiError(err)}` }),
  });

  const reconcileMutation = useMutation({
    mutationFn: async (ref: string) => (await apiClient.post(`/payments/${ref}/reconcile`)).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['payments'] });
      setFeedback({ type: 'success', text: 'Payment reconciled.' });
    },
  });

  const refundMutation = useMutation({
    mutationFn: async () => {
      if (!refundTarget) return;
      return (
        await apiClient.post(`/payments/${refundTarget.paymentReference}/refund`, {
          amount: refundTarget.authoritativeAmount,
          reason: refundReason,
        })
      ).data;
    },
    onSuccess: (r) => {
      qc.invalidateQueries({ queryKey: ['payments'] });
      setRefundTarget(null);
      setFeedback({ type: 'success', text: `Refund ${r.refundReference} processed for ₹${r.refundAmount.toFixed(2)}.` });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const openReceipt = async (ref: string) => {
    try {
      const res = await apiClient.get(`/payments/${ref}/receipt`);
      setReceipt(res.data);
    } catch (err) {
      setFeedback({ type: 'error', text: extractApiError(err) });
    }
  };

  return (
    <Stack spacing={3}>
      {feedback && <Alert severity={feedback.type} onClose={() => setFeedback(null)}>{feedback.text}</Alert>}

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>
            Initiate Payment (Authoritative Backend Amount + Idempotency)
          </Typography>
          <Grid container spacing={2} alignItems="center">
            <Grid size={{ xs: 12, md: 5 }}>
              <TextField
                select
                fullWidth
                label="Unpaid Order"
                value={selectedOrder?.orderReference || ''}
                onChange={(e) => setOrderRef(e.target.value)}
              >
                {unpaidOrders.length === 0 ? (
                  <MenuItem value="" disabled>No unpaid orders — create one in Orders first</MenuItem>
                ) : (
                  unpaidOrders.map((o) => (
                    <MenuItem key={o.id} value={o.orderReference}>
                      {o.orderReference} — ₹{o.totalAmount.toFixed(2)} ({o.status})
                    </MenuItem>
                  ))
                )}
              </TextField>
            </Grid>
            <Grid size={{ xs: 12, md: 4 }}>
              <FormControlLabel
                control={<Switch checked={simulateTamper} onChange={(e) => setSimulateTamper(e.target.checked)} />}
                label="Simulate Client Amount Tampering"
              />
              {simulateTamper && (
                <TextField
                  size="small"
                  label="Tampered Client Amount (INR)"
                  value={tamperedAmount}
                  onChange={(e) => setTamperedAmount(e.target.value)}
                  sx={{ mt: 1 }}
                  fullWidth
                />
              )}
            </Grid>
            <Grid size={{ xs: 12, md: 3 }}>
              <Button
                fullWidth
                variant="contained"
                size="large"
                disabled={!selectedOrder || initiateMutation.isPending}
                onClick={() => initiateMutation.mutate()}
              >
                {selectedOrder ? `Pay ₹${selectedOrder.totalAmount.toFixed(2)}` : 'Initiate Payment'}
              </Button>
            </Grid>
          </Grid>
        </CardContent>
      </Card>

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>
            Payments Ledger
          </Typography>
          <div tabIndex={0} role="region" aria-label="Payments table" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Payments lifecycle, cryptographic verification, and receipts</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Payment Ref</TableCell>
                  <TableCell scope="col">Provider</TableCell>
                  <TableCell scope="col">Gateway Order</TableCell>
                  <TableCell scope="col">Authoritative Amount</TableCell>
                  <TableCell scope="col">Status</TableCell>
                  <TableCell scope="col">Reconciled</TableCell>
                  <TableCell scope="col">Actions</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {(paymentsPage?.content || []).length === 0 ? (
                  <TableRow><TableCell colSpan={7}>No payments initiated yet.</TableCell></TableRow>
                ) : (
                  (paymentsPage?.content || []).map((p) => (
                    <TableRow key={p.id}>
                      <TableCell><strong>{p.paymentReference}</strong></TableCell>
                      <TableCell>{p.provider}</TableCell>
                      <TableCell><code>{p.gatewayOrderId}</code></TableCell>
                      <TableCell><strong>₹{p.authoritativeAmount.toFixed(2)}</strong></TableCell>
                      <TableCell>
                        <Chip
                          size="small"
                          label={p.status}
                          color={p.status === 'SUCCESS' ? 'success' : p.status === 'FAILED' ? 'error' : 'warning'}
                        />
                      </TableCell>
                      <TableCell>{p.reconciled ? 'Yes' : 'No'}</TableCell>
                      <TableCell>
                        <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap>
                          {p.status === 'PENDING' && (
                            <>
                              <Button size="small" variant="contained" color="success" onClick={() => completeTrustedPayment.mutate(p)}>
                                Authorize &amp; Verify
                              </Button>
                              <Button size="small" variant="outlined" color="error" onClick={() => spoofStatusBypass.mutate(p)}>
                                Spoof SUCCESS
                              </Button>
                            </>
                          )}
                          {p.status === 'SUCCESS' && (
                            <Button size="small" variant="outlined" onClick={() => openReceipt(p.paymentReference)}>
                              Receipt
                            </Button>
                          )}
                          {isAdmin && !p.reconciled && (
                            <Button size="small" variant="outlined" onClick={() => reconcileMutation.mutate(p.paymentReference)}>
                              Reconcile
                            </Button>
                          )}
                          {isAdmin && p.status === 'SUCCESS' && (
                            <Button size="small" variant="outlined" color="warning" onClick={() => setRefundTarget(p)}>
                              Refund
                            </Button>
                          )}
                        </Stack>
                      </TableCell>
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>

      <AccessibleModal open={Boolean(receipt)} title="Verified Payment Receipt" onClose={() => setReceipt(null)}>
        <pre className="code-block">{JSON.stringify(receipt, null, 2)}</pre>
        <Box sx={{ mt: 2, display: 'flex', justifyContent: 'flex-end' }}>
          <Button
            variant="contained"
            onClick={() => {
              const blob = new Blob([JSON.stringify(receipt, null, 2)], { type: 'application/json' });
              const url = URL.createObjectURL(blob);
              const a = document.createElement('a');
              a.href = url;
              a.download = `${(receipt?.receiptNumber as string) || 'receipt'}.json`;
              a.click();
              URL.revokeObjectURL(url);
            }}
          >
            Download JSON Receipt
          </Button>
        </Box>
      </AccessibleModal>

      <AccessibleModal open={Boolean(refundTarget)} title={`Refund ${refundTarget?.paymentReference || ''}`} onClose={() => setRefundTarget(null)}>
        <Stack spacing={2}>
          <Typography variant="body2">
            Authoritative Refund Amount: <strong>₹{refundTarget?.authoritativeAmount.toFixed(2)}</strong>
          </Typography>
          <TextField label="Refund Reason" fullWidth required value={refundReason} onChange={(e) => setRefundReason(e.target.value)} />
          <Stack direction="row" spacing={1} justifyContent="flex-end">
            <Button onClick={() => setRefundTarget(null)}>Cancel</Button>
            <Button variant="contained" color="warning" onClick={() => refundMutation.mutate()}>
              Process Refund
            </Button>
          </Stack>
        </Stack>
      </AccessibleModal>
    </Stack>
  );
};
