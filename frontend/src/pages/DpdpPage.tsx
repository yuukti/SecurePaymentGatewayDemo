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
import { apiClient, extractApiError } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { ConsentRecord, PrivacyRequestRecord, RetentionPolicy } from '../types/api';
import { AccessibleModal } from '../components/AccessibleModal';

export const DpdpPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const qc = useQueryClient();
  const [feedback, setFeedback] = useState<{ type: 'success' | 'error'; text: string } | null>(null);
  const [consentForm, setConsentForm] = useState({
    purposeCode: 'SECURITY_ALERTS',
    purposeDescription: 'Receive transactional and security tampering alert notifications.',
    consentVersion: 'v1.1',
  });
  const [reqForm, setReqForm] = useState({ requestType: 'DATA_CORRECTION', requestDetails: '' });
  const [exportedData, setExportedData] = useState<Record<string, unknown> | null>(null);

  const { data: dashboard } = useQuery({
    queryKey: ['dpdp-dashboard'],
    queryFn: async () => (await apiClient.get<Record<string, unknown>>('/dpdp/dashboard')).data,
  });

  const { data: consents = [] } = useQuery({
    queryKey: ['dpdp-consents'],
    queryFn: async () => (await apiClient.get<ConsentRecord[]>('/dpdp/consents')).data,
  });

  const { data: requests = [] } = useQuery({
    queryKey: ['dpdp-requests'],
    queryFn: async () => (await apiClient.get<PrivacyRequestRecord[]>('/dpdp/requests')).data,
  });

  const { data: policies = [] } = useQuery({
    queryKey: ['dpdp-policies'],
    queryFn: async () => (await apiClient.get<RetentionPolicy[]>('/dpdp/retention-policies')).data,
  });

  const grantConsent = useMutation({
    mutationFn: async () => (await apiClient.post('/dpdp/consents', { ...consentForm, collectionChannel: 'WEB_UI' })).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['dpdp-consents'] });
      qc.invalidateQueries({ queryKey: ['dpdp-dashboard'] });
      setFeedback({ type: 'success', text: 'Consent recorded with UTC timestamp and version.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const withdrawConsent = useMutation({
    mutationFn: async (id: string) => (await apiClient.post(`/dpdp/consents/${id}/withdraw`)).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['dpdp-consents'] });
      qc.invalidateQueries({ queryKey: ['dpdp-dashboard'] });
      setFeedback({ type: 'success', text: 'Consent withdrawn and logged.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const submitRequest = useMutation({
    mutationFn: async () => (await apiClient.post('/dpdp/requests', reqForm)).data,
    onSuccess: (r: PrivacyRequestRecord) => {
      qc.invalidateQueries({ queryKey: ['dpdp-requests'] });
      qc.invalidateQueries({ queryKey: ['dpdp-dashboard'] });
      setReqForm({ requestType: 'DATA_CORRECTION', requestDetails: '' });
      setFeedback({
        type: 'success',
        text: `Privacy request ${r.requestReference} submitted.${r.legalRetentionHold ? ' Statutory financial retention hold flagged.' : ''}`,
      });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const resolveRequest = useMutation({
    mutationFn: async ({ id, status }: { id: string; status: string }) =>
      (await apiClient.patch(`/dpdp/requests/${id}`, { status, resolutionNotes: `Reviewed by admin (${status})` })).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['dpdp-requests'] });
      qc.invalidateQueries({ queryKey: ['dpdp-dashboard'] });
      setFeedback({ type: 'success', text: 'Privacy request updated respecting legal retention holds.' });
    },
    onError: (err) => setFeedback({ type: 'error', text: extractApiError(err) }),
  });

  const exportPersonalData = async () => {
    try {
      const res = await apiClient.get('/dpdp/personal-data/export');
      setExportedData(res.data);
    } catch (err) {
      setFeedback({ type: 'error', text: extractApiError(err) });
    }
  };

  return (
    <Stack spacing={3}>
      <Alert severity="info">
        <strong>India DPDP Act 2023 Technical Controls:</strong> Demonstrates consent lifecycle, data principal rights (access, export, correction, erasure, grievance), and statutory retention holds on financial/audit records. Full legal compliance also requires organizational policies, grievance officer operations, and formal assessment.
      </Alert>

      {feedback && <Alert severity={feedback.type} onClose={() => setFeedback(null)}>{feedback.text}</Alert>}

      <Grid container spacing={2}>
        {[
          { label: 'Total Consents', value: Number(dashboard?.totalConsents || 0) },
          { label: 'Active Consents', value: Number(dashboard?.activeConsents || 0) },
          { label: 'Withdrawn Consents', value: Number(dashboard?.withdrawnConsents || 0) },
          { label: 'Pending Corrections', value: Number(dashboard?.pendingCorrectionRequests || 0) },
          { label: 'Pending Erasures', value: Number(dashboard?.pendingErasureRequests || 0) },
          { label: 'Data Access Audit Events', value: Number(dashboard?.dataAccessEventsCount || 0) },
        ].map((kpi) => (
          <Grid key={kpi.label} size={{ xs: 6, sm: 4, md: 2 }}>
            <Card>
              <CardContent>
                <Typography variant="caption" color="text.secondary">{kpi.label}</Typography>
                <Typography variant="h2" sx={{ fontSize: '1.5rem' }}>{kpi.value}</Typography>
              </CardContent>
            </Card>
          </Grid>
        ))}
      </Grid>

      <Grid container spacing={2.5}>
        <Grid size={{ xs: 12, md: 6 }}>
          <Card>
            <CardContent>
              <Typography variant="h3" gutterBottom>Register New Consent</Typography>
              <Stack spacing={2}>
                <TextField label="Purpose Code" fullWidth value={consentForm.purposeCode} onChange={(e) => setConsentForm({ ...consentForm, purposeCode: e.target.value })} />
                <TextField label="Purpose Description" fullWidth multiline rows={2} value={consentForm.purposeDescription} onChange={(e) => setConsentForm({ ...consentForm, purposeDescription: e.target.value })} />
                <TextField label="Consent Notice Version" fullWidth value={consentForm.consentVersion} onChange={(e) => setConsentForm({ ...consentForm, consentVersion: e.target.value })} />
                <Stack direction="row" spacing={1}>
                  <Button variant="contained" onClick={() => grantConsent.mutate()}>Grant Consent</Button>
                  <Button variant="outlined" color="secondary" onClick={exportPersonalData}>View &amp; Export My Personal Data</Button>
                </Stack>
              </Stack>
            </CardContent>
          </Card>
        </Grid>

        <Grid size={{ xs: 12, md: 6 }}>
          <Card>
            <CardContent>
              <Typography variant="h3" gutterBottom>Submit Data Principal Request</Typography>
              <Stack spacing={2}>
                <TextField
                  select
                  label="Request Type"
                  fullWidth
                  value={reqForm.requestType}
                  onChange={(e) => setReqForm({ ...reqForm, requestType: e.target.value })}
                >
                  <MenuItem value="DATA_CORRECTION">Data Correction</MenuItem>
                  <MenuItem value="DATA_ERASURE">Data Erasure (Respects Statutory Financial Hold)</MenuItem>
                  <MenuItem value="DATA_EXPORT">Data Portability / Export</MenuItem>
                  <MenuItem value="GRIEVANCE">Privacy Grievance</MenuItem>
                </TextField>
                <TextField
                  label="Request Details"
                  fullWidth
                  multiline
                  rows={3}
                  required
                  value={reqForm.requestDetails}
                  onChange={(e) => setReqForm({ ...reqForm, requestDetails: e.target.value })}
                />
                <Button variant="contained" disabled={!reqForm.requestDetails.trim()} onClick={() => submitRequest.mutate()}>
                  Submit Privacy Request
                </Button>
              </Stack>
            </CardContent>
          </Card>
        </Grid>
      </Grid>

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>Consent Ledger</Typography>
          <div tabIndex={0} role="region" aria-label="Consent records table" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Timestamped DPDP consent records</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Purpose</TableCell>
                  <TableCell scope="col">Version</TableCell>
                  <TableCell scope="col">Channel</TableCell>
                  <TableCell scope="col">Status</TableCell>
                  <TableCell scope="col">Granted At</TableCell>
                  <TableCell scope="col">Action</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {consents.map((c) => (
                  <TableRow key={c.id}>
                    <TableCell>
                      <strong>{c.purposeCode}</strong>
                      <Typography variant="caption" display="block" color="text.secondary">{c.purposeDescription}</Typography>
                    </TableCell>
                    <TableCell>{c.consentVersion}</TableCell>
                    <TableCell>{c.collectionChannel}</TableCell>
                    <TableCell>
                      <Chip size="small" label={c.status} color={c.status === 'GRANTED' ? 'success' : 'default'} />
                    </TableCell>
                    <TableCell>{new Date(c.grantedAt).toLocaleString()}</TableCell>
                    <TableCell>
                      {c.status === 'GRANTED' && (
                        <Button size="small" variant="outlined" color="warning" onClick={() => withdrawConsent.mutate(c.id)}>
                          Withdraw
                        </Button>
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>Data Principal Requests</Typography>
          <div tabIndex={0} role="region" aria-label="Privacy requests table" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Correction, erasure, export, and grievance requests</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Ref</TableCell>
                  <TableCell scope="col">Type</TableCell>
                  <TableCell scope="col">Status</TableCell>
                  <TableCell scope="col">Legal Hold</TableCell>
                  <TableCell scope="col">Details / Resolution</TableCell>
                  {isAdmin && <TableCell scope="col">Admin Review</TableCell>}
                </TableRow>
              </TableHead>
              <TableBody>
                {requests.length === 0 ? (
                  <TableRow><TableCell colSpan={isAdmin ? 6 : 5}>No privacy requests submitted yet.</TableCell></TableRow>
                ) : (
                  requests.map((r) => (
                    <TableRow key={r.id}>
                      <TableCell><strong>{r.requestReference}</strong></TableCell>
                      <TableCell>{r.requestType}</TableCell>
                      <TableCell><Chip size="small" label={r.status} color={r.status === 'PENDING' ? 'warning' : 'success'} /></TableCell>
                      <TableCell>{r.legalRetentionHold ? <Chip size="small" label="STATUTORY HOLD" color="error" /> : 'No'}</TableCell>
                      <TableCell>
                        <Typography variant="body2">{r.requestDetails}</Typography>
                        {r.resolutionNotes && <Typography variant="caption" color="text.secondary">{r.resolutionNotes}</Typography>}
                      </TableCell>
                      {isAdmin && (
                        <TableCell>
                          {r.status === 'PENDING' && (
                            <Stack direction="row" spacing={1}>
                              <Button size="small" variant="contained" onClick={() => resolveRequest.mutate({ id: r.id, status: 'COMPLETED' })}>
                                Complete
                              </Button>
                              <Button size="small" variant="outlined" color="error" onClick={() => resolveRequest.mutate({ id: r.id, status: 'REJECTED' })}>
                                Reject
                              </Button>
                            </Stack>
                          )}
                        </TableCell>
                      )}
                    </TableRow>
                  ))
                )}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>Data Processing Purpose &amp; Retention Policy Register</Typography>
          <div tabIndex={0} role="region" aria-label="Retention policies table" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Configured DPDP and statutory retention policies</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Category</TableCell>
                  <TableCell scope="col">Retention (Days)</TableCell>
                  <TableCell scope="col">Legal Basis</TableCell>
                  <TableCell scope="col">Auto-Delete</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {policies.map((p) => (
                  <TableRow key={p.id}>
                    <TableCell>
                      <strong>{p.dataCategory}</strong>
                      <Typography variant="caption" display="block" color="text.secondary">{p.description}</Typography>
                    </TableCell>
                    <TableCell>{p.retentionDays} days</TableCell>
                    <TableCell>{p.legalBasis}</TableCell>
                    <TableCell>
                      <Chip size="small" label={p.autoDeleteAllowed ? 'Eligible' : 'Preserved (Statutory)'} color={p.autoDeleteAllowed ? 'info' : 'warning'} />
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>

      <AccessibleModal open={Boolean(exportedData)} title="Personal Data Export (DPDP Access Right)" onClose={() => setExportedData(null)}>
        <pre className="code-block">{JSON.stringify(exportedData, null, 2)}</pre>
        <Box sx={{ mt: 2, display: 'flex', justifyContent: 'flex-end' }}>
          <Button
            variant="contained"
            onClick={() => {
              const blob = new Blob([JSON.stringify(exportedData, null, 2)], { type: 'application/json' });
              const url = URL.createObjectURL(blob);
              const a = document.createElement('a');
              a.href = url;
              a.download = `dpdp-personal-data-export.json`;
              a.click();
              URL.revokeObjectURL(url);
            }}
          >
            Download JSON Export
          </Button>
        </Box>
      </AccessibleModal>
    </Stack>
  );
};
