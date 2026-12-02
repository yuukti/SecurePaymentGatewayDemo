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
  Switch,
  Tab,
  Tabs,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  TextField,
  Typography,
} from '@mui/material';
import OpenInNewIcon from '@mui/icons-material/OpenInNew';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient, extractApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { AccessibleModal } from '../components/AccessibleModal';

export const IntegrationsAndTaxPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const qc = useQueryClient();
  const [tab, setTab] = useState(0);
  const [discom, setDiscom] = useState('');
  const [meterType, setMeterType] = useState('');
  const [search, setSearch] = useState('');
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);
  const [taxModalOpen, setTaxModalOpen] = useState(false);
  const [taxForm, setTaxForm] = useState({
    taxCode: '',
    taxName: '',
    applicableScope: 'ALL_UTILITY',
    calculationType: 'PERCENTAGE',
    rate: '2.50',
    active: true,
    description: '',
  });

  const summaryQuery = useQuery({
    queryKey: ['uppcl-summary'],
    queryFn: async () => (await apiClient.get<{ totalConsumers: number; discoms: Array<{ discomCode: string; total: number; postpaid: number; prepaid: number }> }>('/integrations/uppcl/summary')).data,
  });

  const consumersQuery = useQuery({
    queryKey: ['uppcl-consumers', discom, meterType, search],
    queryFn: async () => {
      const params = new URLSearchParams({ size: '125' });
      if (discom) params.set('discom', discom);
      if (meterType) params.set('meterType', meterType);
      if (search.trim()) params.set('search', search.trim());
      return (await apiClient.get<{ content: any[]; totalElements: number }>(`/integrations/uppcl/consumers?${params}`)).data;
    },
  });

  const clientsQuery = useQuery({
    queryKey: ['integration-clients'],
    queryFn: async () => (await apiClient.get<any[]>('/integrations/clients')).data,
  });

  const deliveriesQuery = useQuery({
    queryKey: ['webhook-deliveries'],
    queryFn: async () => (await apiClient.get<{ content: any[] }>('/integrations/deliveries?size=50')).data,
  });

  const taxesQuery = useQuery({
    queryKey: ['tax-configurations', isAdmin],
    queryFn: async () => (await apiClient.get<any[]>(isAdmin ? '/taxes' : '/taxes/active?scope=ALL')).data,
  });

  const toggleTaxMutation = useMutation({
    mutationFn: async ({ id, active }: { id: string; active: boolean }) =>
      (await apiClient.patch(`/taxes/${id}/status`, { active })).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['tax-configurations'] });
      setFeedback({ type: 'success', text: 'Tax configuration updated. All subsequent orders/webhooks immediately apply the updated rules.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const createTaxMutation = useMutation({
    mutationFn: async () =>
      (await apiClient.post('/taxes', { ...taxForm, rate: Number(taxForm.rate) })).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['tax-configurations'] });
      setTaxModalOpen(false);
      setTaxForm({ taxCode: '', taxName: '', applicableScope: 'ALL_UTILITY', calculationType: 'PERCENTAGE', rate: '2.50', active: true, description: '' });
      setFeedback({ type: 'success', text: 'New configurable tax/levy rule created.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  return (
    <Stack spacing={3}>
      {feedback && <Alert severity={feedback.type} onClose={() => setFeedback(null)}>{feedback.text}</Alert>}

      <Alert severity="info">
        <strong>Live External Partner Portals (Over TLS 1.3):</strong> Launch the containerized external Angular 19 and PHP 8.3 UPPCL consumer apps to test signed inbound/outbound webhooks end-to-end.
        <Stack direction="row" spacing={1.5} sx={{ mt: 1.5 }} flexWrap="wrap" useFlexGap>
          <Button size="small" variant="contained" color="error" endIcon={<OpenInNewIcon />} href="/angular-portal/" target="_blank" rel="noopener noreferrer">
            Open External Angular 19 Portal
          </Button>
          <Button size="small" variant="contained" color="secondary" endIcon={<OpenInNewIcon />} href="/php-portal/" target="_blank" rel="noopener noreferrer">
            Open External PHP 8.3 Portal
          </Button>
        </Stack>
      </Alert>

      <Grid container spacing={2}>
        {(summaryQuery.data?.discoms || []).map((d) => (
          <Grid key={d.discomCode} size={{ xs: 6, sm: 4, md: 2.4 }}>
            <Card sx={{ borderTop: '4px solid #0f3d6e' }}>
              <CardContent>
                <Typography variant="subtitle2" fontWeight={700}>{d.discomCode}</Typography>
                <Typography variant="h2" sx={{ fontSize: '1.5rem' }}>{d.total}</Typography>
                <Typography variant="caption" color="text.secondary">
                  {d.postpaid} Postpaid · {d.prepaid} Prepaid
                </Typography>
              </CardContent>
            </Card>
          </Grid>
        ))}
      </Grid>

      <Tabs value={tab} onChange={(_, v) => setTab(v)} aria-label="UPPCL and Webhook tabs">
        <Tab label={`UPPCL Consumers (${summaryQuery.data?.totalConsumers || 125})`} />
        <Tab label="Configurable Multi-Tax Engine" />
        <Tab label="External Clients & Mobile Snippet" />
        <Tab label="Webhook Delivery Ledger" />
      </Tabs>

      {tab === 0 && (
        <Card>
          <CardContent>
            <Stack direction="row" spacing={1.5} sx={{ mb: 2 }} flexWrap="wrap" useFlexGap>
              <TextField select size="small" label="DISCOM" sx={{ minWidth: 160 }} value={discom} onChange={(e) => setDiscom(e.target.value)}>
                <MenuItem value="">All 5 DISCOMs</MenuItem>
                {['DVVNL', 'MVVNL', 'PVVNL', 'PUVVNL', 'KESCO'].map((d) => (
                  <MenuItem key={d} value={d}>{d}</MenuItem>
                ))}
              </TextField>
              <TextField select size="small" label="Meter Type" sx={{ minWidth: 160 }} value={meterType} onChange={(e) => setMeterType(e.target.value)}>
                <MenuItem value="">All Meters</MenuItem>
                <MenuItem value="POSTPAID">POSTPAID (50)</MenuItem>
                <MenuItem value="PREPAID">PREPAID (75)</MenuItem>
              </TextField>
              <TextField size="small" label="Search account / name / division" sx={{ minWidth: 260 }} value={search} onChange={(e) => setSearch(e.target.value)} />
            </Stack>
            <div tabIndex={0} role="region" aria-label="UPPCL electricity consumers table" className="responsive-table-wrapper">
              <Table size="small">
                <caption className="visually-hidden">125 synthetic UPPCL electricity consumers across 5 DISCOMs</caption>
                <TableHead>
                  <TableRow>
                    <TableCell scope="col">Account No</TableCell>
                    <TableCell scope="col">DISCOM</TableCell>
                    <TableCell scope="col">Division</TableCell>
                    <TableCell scope="col">Consumer</TableCell>
                    <TableCell scope="col">Meter</TableCell>
                    <TableCell scope="col">Bill / Balance</TableCell>
                    <TableCell scope="col">Status / STS Token</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {(consumersQuery.data?.content || []).map((c) => (
                    <TableRow key={c.id}>
                      <TableCell><strong>{c.accountNumber}</strong></TableCell>
                      <TableCell><Chip size="small" label={c.discomCode} color="primary" variant="outlined" /></TableCell>
                      <TableCell>{c.divisionName}</TableCell>
                      <TableCell>{c.consumerName}</TableCell>
                      <TableCell>
                        <Chip size="small" label={c.meterType} color={c.meterType === 'POSTPAID' ? 'info' : 'success'} />
                      </TableCell>
                      <TableCell>
                        {c.meterType === 'POSTPAID'
                          ? `₹${(Number(c.billAmount || 0) + Number(c.latePaymentSurcharge || 0)).toFixed(2)}`
                          : `₹${Number(c.currentBalance || 0).toFixed(2)}`}
                      </TableCell>
                      <TableCell>{c.meterType === 'POSTPAID' ? c.billStatus : (c.lastStsToken || 'Active Prepaid')}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          </CardContent>
        </Card>
      )}

      {tab === 1 && (
        <Card>
          <CardContent>
            <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2 }}>
              <Box>
                <Typography variant="h3">Configurable Multi-Tax &amp; Levy Rules</Typography>
                <Typography variant="body2" color="text.secondary">
                  Product-level tax engine supporting GST, State Electricity Duty, Green Energy Cess, Convenience Fees, or custom levies (Percentage or Flat INR).
                </Typography>
              </Box>
              {isAdmin && (
                <Button variant="contained" onClick={() => setTaxModalOpen(true)}>
                  Add Tax / Levy Rule
                </Button>
              )}
            </Box>
            <div tabIndex={0} role="region" aria-label="Tax rules table" className="responsive-table-wrapper">
              <Table size="small">
                <caption className="visually-hidden">Configured tax and levy rules</caption>
                <TableHead>
                  <TableRow>
                    <TableCell scope="col">Tax Code</TableCell>
                    <TableCell scope="col">Name &amp; Description</TableCell>
                    <TableCell scope="col">Scope</TableCell>
                    <TableCell scope="col">Type</TableCell>
                    <TableCell scope="col">Rate</TableCell>
                    <TableCell scope="col">Active</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {(taxesQuery.data || []).map((t) => (
                    <TableRow key={t.id}>
                      <TableCell><strong>{t.taxCode}</strong></TableCell>
                      <TableCell>
                        <strong>{t.taxName}</strong>
                        <Typography variant="caption" display="block" color="text.secondary">{t.description}</Typography>
                      </TableCell>
                      <TableCell>{t.applicableScope}</TableCell>
                      <TableCell>{t.calculationType}</TableCell>
                      <TableCell>{t.calculationType === 'FLAT' ? `₹${Number(t.rate).toFixed(2)}` : `${Number(t.rate).toFixed(2)}%`}</TableCell>
                      <TableCell>
                        {isAdmin ? (
                          <Switch checked={Boolean(t.active)} onChange={(e) => toggleTaxMutation.mutate({ id: t.id, active: e.target.checked })} inputProps={{ 'aria-label': `Toggle ${t.taxCode}` }} />
                        ) : (
                          <Chip size="small" label={t.active ? 'ACTIVE' : 'OFF'} color={t.active ? 'success' : 'default'} />
                        )}
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          </CardContent>
        </Card>
      )}

      {tab === 2 && (
        <Stack spacing={2}>
          <Card>
            <CardContent>
              <Typography variant="h3" gutterBottom>Registered External Partner Clients</Typography>
              <div tabIndex={0} role="region" aria-label="Integration clients table" className="responsive-table-wrapper">
                <Table size="small">
                  <caption className="visually-hidden">Registered Angular, PHP, and Mobile webhook clients</caption>
                  <TableHead>
                    <TableRow>
                      <TableCell scope="col">Client ID</TableCell>
                      <TableCell scope="col">Name</TableCell>
                      <TableCell scope="col">Integration Type</TableCell>
                      <TableCell scope="col">Outbound Callback URL</TableCell>
                      <TableCell scope="col">Secret</TableCell>
                      <TableCell scope="col">Status</TableCell>
                    </TableRow>
                  </TableHead>
                  <TableBody>
                    {(clientsQuery.data || []).map((cl) => (
                      <TableRow key={cl.id}>
                        <TableCell><strong>{cl.clientId}</strong></TableCell>
                        <TableCell>{cl.clientName}</TableCell>
                        <TableCell>{cl.clientType}</TableCell>
                        <TableCell><code>{cl.callbackUrl || 'Pull / Mobile Push'}</code></TableCell>
                        <TableCell><code>{cl.secretHint}</code></TableCell>
                        <TableCell><Chip size="small" label={cl.active ? 'ACTIVE' : 'DISABLED'} color="success" /></TableCell>
                      </TableRow>
                    ))}
                  </TableBody>
                </Table>
              </div>
            </CardContent>
          </Card>

          <Card>
            <CardContent>
              <Typography variant="h3" gutterBottom>Mobile App / External Backend Signed Webhook Contract</Typography>
              <pre className="code-block">{`# Compute HMAC-SHA256(timestamp + "." + rawBody, clientWebhookSecret) on your backend/BFF:
TS=$(date +%s)
BODY='{"accountNumber":"1100000001"}'
SIG=$(printf "%s.%s" "$TS" "$BODY" | openssl dgst -sha256 -hmac "DemoSecret_MobileApp_HMAC_2026!" | awk '{print $2}')

curl -sk -X POST https://localhost/api/v1/integrations/webhooks/create-order-payment \\
  -H "Content-Type: application/json" \\
  -H "X-Client-Id: UPPCL-MOBILE-APP" \\
  -H "X-Timestamp: $TS" \\
  -H "X-Webhook-Signature: $SIG" \\
  -H "Idempotency-Key: mob-$(date +%s)" \\
  -d "$BODY"`}</pre>
            </CardContent>
          </Card>
        </Stack>
      )}

      {tab === 3 && (
        <Card>
          <CardContent>
            <Typography variant="h3" gutterBottom>Inbound &amp; Outbound Webhook Delivery Audit Ledger</Typography>
            <div tabIndex={0} role="region" aria-label="Webhook deliveries table" className="responsive-table-wrapper">
              <Table size="small">
                <caption className="visually-hidden">Inbound and outbound webhook delivery log</caption>
                <TableHead>
                  <TableRow>
                    <TableCell scope="col">Ref</TableCell>
                    <TableCell scope="col">Direction</TableCell>
                    <TableCell scope="col">Client</TableCell>
                    <TableCell scope="col">Event</TableCell>
                    <TableCell scope="col">Order / Payment</TableCell>
                    <TableCell scope="col">HTTP</TableCell>
                    <TableCell scope="col">HMAC</TableCell>
                    <TableCell scope="col">Latency</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {(deliveriesQuery.data?.content || []).length === 0 ? (
                    <TableRow><TableCell colSpan={8}>No webhook deliveries recorded yet. Trigger a payment from Angular or PHP portal.</TableCell></TableRow>
                  ) : (
                    (deliveriesQuery.data?.content || []).map((d) => (
                      <TableRow key={d.id}>
                        <TableCell><strong>{d.deliveryReference}</strong></TableCell>
                        <TableCell><Chip size="small" label={d.direction} color={d.direction === 'OUTBOUND' ? 'secondary' : 'primary'} /></TableCell>
                        <TableCell>{d.clientId}</TableCell>
                        <TableCell>{d.eventType}</TableCell>
                        <TableCell>{d.orderReference || '—'} / {d.paymentReference || '—'}</TableCell>
                        <TableCell>{d.httpStatus}</TableCell>
                        <TableCell><Chip size="small" label={d.signatureValid ? 'VALID' : 'FAILED'} color={d.signatureValid ? 'success' : 'error'} /></TableCell>
                        <TableCell>{d.latencyMs} ms</TableCell>
                      </TableRow>
                    ))
                  )}
                </TableBody>
              </Table>
            </div>
          </CardContent>
        </Card>
      )}

      <AccessibleModal open={taxModalOpen} title="Add Configurable Tax / Levy Rule" onClose={() => setTaxModalOpen(false)}>
        <Box component="form" onSubmit={(e) => { e.preventDefault(); createTaxMutation.mutate(); }}>
          <Stack spacing={2}>
            <TextField label="Tax Code (e.g. MUNICIPAL_CESS)" required fullWidth value={taxForm.taxCode} onChange={(e) => setTaxForm({ ...taxForm, taxCode: e.target.value })} />
            <TextField label="Display Name" required fullWidth value={taxForm.taxName} onChange={(e) => setTaxForm({ ...taxForm, taxName: e.target.value })} />
            <TextField select label="Applicable Scope" fullWidth value={taxForm.applicableScope} onChange={(e) => setTaxForm({ ...taxForm, applicableScope: e.target.value })}>
              <MenuItem value="ALL_UTILITY">ALL_UTILITY (Postpaid + Prepaid)</MenuItem>
              <MenuItem value="POSTPAID_BILL">POSTPAID_BILL</MenuItem>
              <MenuItem value="PREPAID_RECHARGE">PREPAID_RECHARGE</MenuItem>
              <MenuItem value="SERVICE_ORDER">SERVICE_ORDER</MenuItem>
            </TextField>
            <TextField select label="Calculation Type" fullWidth value={taxForm.calculationType} onChange={(e) => setTaxForm({ ...taxForm, calculationType: e.target.value })}>
              <MenuItem value="PERCENTAGE">PERCENTAGE (%)</MenuItem>
              <MenuItem value="FLAT">FLAT (Fixed INR)</MenuItem>
            </TextField>
            <TextField label="Rate (% or INR)" type="number" inputProps={{ step: '0.01', min: '0' }} required fullWidth value={taxForm.rate} onChange={(e) => setTaxForm({ ...taxForm, rate: e.target.value })} />
            <TextField label="Description" required fullWidth multiline rows={2} value={taxForm.description} onChange={(e) => setTaxForm({ ...taxForm, description: e.target.value })} />
            <Stack direction="row" spacing={1} justifyContent="flex-end">
              <Button type="button" onClick={() => setTaxModalOpen(false)}>Cancel</Button>
              <Button type="submit" variant="contained" disabled={createTaxMutation.isPending}>Save Tax Rule</Button>
            </Stack>
          </Stack>
        </Box>
      </AccessibleModal>
    </Stack>
  );
};
