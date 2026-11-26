import React, { useState } from 'react';
import {
  Button,
  Card,
  CardContent,
  Chip,
  MenuItem,
  Stack,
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
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { apiClient } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import type { AuditEvent, LoginAttempt, PageResponse, SecurityEvent } from '../types/api';
import { AccessibleModal } from '../components/AccessibleModal';

export const AuditLogsPage: React.FC = () => {
  const { isAdmin } = useAuth();
  const qc = useQueryClient();
  const [tab, setTab] = useState(0);
  const [eventTypeFilter, setEventTypeFilter] = useState('');
  const [severityFilter, setSeverityFilter] = useState('');
  const [selectedEvent, setSelectedEvent] = useState<SecurityEvent | null>(null);

  const secQuery = useQuery({
    queryKey: ['security-events', eventTypeFilter, severityFilter],
    queryFn: async () => {
      const params = new URLSearchParams({ size: '50' });
      if (eventTypeFilter) params.set('eventType', eventTypeFilter);
      if (severityFilter) params.set('severity', severityFilter);
      return (await apiClient.get<PageResponse<SecurityEvent>>(`/audit/security-events?${params}`)).data;
    },
  });

  const auditQuery = useQuery({
    queryKey: ['audit-events'],
    queryFn: async () => (await apiClient.get<PageResponse<AuditEvent>>('/audit/events?size=50')).data,
    enabled: isAdmin && tab === 1,
  });

  const loginQuery = useQuery({
    queryKey: ['login-attempts'],
    queryFn: async () => (await apiClient.get<PageResponse<LoginAttempt>>('/audit/login-attempts?size=50')).data,
    enabled: isAdmin && tab === 2,
  });

  const markReviewed = useMutation({
    mutationFn: async (id: string) => (await apiClient.patch(`/audit/security-events/${id}/remediation`, { status: 'REVIEWED' })).data,
    onSuccess: () => {
      qc.invalidateQueries({ queryKey: ['security-events'] });
      setSelectedEvent(null);
    },
  });

  return (
    <Stack spacing={2.5}>
      <Tabs value={tab} onChange={(_, v) => setTab(v)} aria-label="Audit log categories">
        <Tab label="Security Events" />
        {isAdmin && <Tab label="System Audit Trail" />}
        {isAdmin && <Tab label="Login Attempts" />}
      </Tabs>

      {tab === 0 && (
        <Card>
          <CardContent>
            {isAdmin && (
              <Stack direction="row" spacing={2} sx={{ mb: 2 }} flexWrap="wrap" useFlexGap>
                <TextField select size="small" label="Event Type" sx={{ minWidth: 220 }} value={eventTypeFilter} onChange={(e) => setEventTypeFilter(e.target.value)}>
                  <MenuItem value="">All Types</MenuItem>
                  <MenuItem value="PAYMENT_TAMPERING">PAYMENT_TAMPERING</MenuItem>
                  <MenuItem value="STATUS_MANIPULATION">STATUS_MANIPULATION</MenuItem>
                  <MenuItem value="IDOR_ATTEMPT">IDOR_ATTEMPT</MenuItem>
                  <MenuItem value="IDENTITY_MANIPULATION">IDENTITY_MANIPULATION</MenuItem>
                  <MenuItem value="JWT_INVALID">JWT_INVALID</MenuItem>
                  <MenuItem value="PRIVILEGE_ESCALATION">PRIVILEGE_ESCALATION</MenuItem>
                  <MenuItem value="REPLAY_DETECTED">REPLAY_DETECTED</MenuItem>
                  <MenuItem value="LOGIN_FAILURE">LOGIN_FAILURE</MenuItem>
                </TextField>
                <TextField select size="small" label="Severity" sx={{ minWidth: 160 }} value={severityFilter} onChange={(e) => setSeverityFilter(e.target.value)}>
                  <MenuItem value="">All Severities</MenuItem>
                  <MenuItem value="CRITICAL">CRITICAL</MenuItem>
                  <MenuItem value="HIGH">HIGH</MenuItem>
                  <MenuItem value="MEDIUM">MEDIUM</MenuItem>
                  <MenuItem value="LOW">LOW</MenuItem>
                </TextField>
              </Stack>
            )}
            <div tabIndex={0} role="region" aria-label="Security events table" className="responsive-table-wrapper">
              <Table size="small">
                <caption className="visually-hidden">Sanitized security events (never contains passwords or tokens)</caption>
                <TableHead>
                  <TableRow>
                    <TableCell scope="col">Event ID</TableCell>
                    <TableCell scope="col">User</TableCell>
                    <TableCell scope="col">Event Type</TableCell>
                    <TableCell scope="col">Severity</TableCell>
                    <TableCell scope="col">Endpoint</TableCell>
                    <TableCell scope="col">HTTP</TableCell>
                    <TableCell scope="col">Detection</TableCell>
                    <TableCell scope="col">Remediation</TableCell>
                    <TableCell scope="col">Inspect</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {(secQuery.data?.content || []).map((ev) => (
                    <TableRow key={ev.id}>
                      <TableCell><strong>{ev.eventReference}</strong></TableCell>
                      <TableCell>{ev.userCode || 'ANONYMOUS'}</TableCell>
                      <TableCell>{ev.eventType}</TableCell>
                      <TableCell><Chip size="small" label={ev.severity} color={ev.severity === 'CRITICAL' || ev.severity === 'HIGH' ? 'error' : 'warning'} /></TableCell>
                      <TableCell><code>{ev.httpMethod} {ev.endpoint}</code></TableCell>
                      <TableCell>{ev.httpStatus}</TableCell>
                      <TableCell>{ev.detectionResult}</TableCell>
                      <TableCell>{ev.remediationStatus}</TableCell>
                      <TableCell>
                        <Button size="small" variant="outlined" onClick={() => setSelectedEvent(ev)}>Details</Button>
                      </TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          </CardContent>
        </Card>
      )}

      {tab === 1 && isAdmin && (
        <Card>
          <CardContent>
            <div tabIndex={0} role="region" aria-label="Audit trail table" className="responsive-table-wrapper">
              <Table size="small">
                <caption className="visually-hidden">System audit trail</caption>
                <TableHead>
                  <TableRow>
                    <TableCell scope="col">Ref</TableCell>
                    <TableCell scope="col">Actor</TableCell>
                    <TableCell scope="col">Action</TableCell>
                    <TableCell scope="col">Entity</TableCell>
                    <TableCell scope="col">Correlation ID</TableCell>
                    <TableCell scope="col">Timestamp (UTC)</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {(auditQuery.data?.content || []).map((a) => (
                    <TableRow key={a.id}>
                      <TableCell>{a.eventReference}</TableCell>
                      <TableCell>{a.actorCode}</TableCell>
                      <TableCell><strong>{a.action}</strong></TableCell>
                      <TableCell>{a.entityType} ({a.entityId})</TableCell>
                      <TableCell><code>{a.correlationId}</code></TableCell>
                      <TableCell>{new Date(a.createdAt).toLocaleString()}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          </CardContent>
        </Card>
      )}

      {tab === 2 && isAdmin && (
        <Card>
          <CardContent>
            <div tabIndex={0} role="region" aria-label="Login attempts table" className="responsive-table-wrapper">
              <Table size="small">
                <caption className="visually-hidden">Authentication login attempt records</caption>
                <TableHead>
                  <TableRow>
                    <TableCell scope="col">Email</TableCell>
                    <TableCell scope="col">Outcome</TableCell>
                    <TableCell scope="col">Reason</TableCell>
                    <TableCell scope="col">IP Address</TableCell>
                    <TableCell scope="col">Timestamp</TableCell>
                  </TableRow>
                </TableHead>
                <TableBody>
                  {(loginQuery.data?.content || []).map((l) => (
                    <TableRow key={l.id}>
                      <TableCell>{l.email}</TableCell>
                      <TableCell><Chip size="small" label={l.success ? 'SUCCESS' : 'FAILED'} color={l.success ? 'success' : 'error'} /></TableCell>
                      <TableCell>{l.failureReason || '—'}</TableCell>
                      <TableCell>{l.ipAddress}</TableCell>
                      <TableCell>{new Date(l.createdAt).toLocaleString()}</TableCell>
                    </TableRow>
                  ))}
                </TableBody>
              </Table>
            </div>
          </CardContent>
        </Card>
      )}

      <AccessibleModal open={Boolean(selectedEvent)} title={`Security Event ${selectedEvent?.eventReference || ''}`} onClose={() => setSelectedEvent(null)}>
        {selectedEvent && (
          <Stack spacing={1.5}>
            <Typography variant="body2"><strong>Type:</strong> {selectedEvent.eventType} ({selectedEvent.severity})</Typography>
            <Typography variant="body2"><strong>User:</strong> {selectedEvent.userCode || 'ANONYMOUS'}</Typography>
            <Typography variant="body2"><strong>Endpoint:</strong> {selectedEvent.httpMethod} {selectedEvent.endpoint} (HTTP {selectedEvent.httpStatus})</Typography>
            <Typography variant="body2"><strong>Correlation ID:</strong> <code>{selectedEvent.correlationId}</code></Typography>
            <Typography variant="body2"><strong>Timestamp:</strong> {new Date(selectedEvent.createdAt).toISOString()}</Typography>
            <Typography variant="body2"><strong>Detection / Remediation:</strong> {selectedEvent.detectionResult} / {selectedEvent.remediationStatus}</Typography>
            <pre className="code-block">{selectedEvent.details}</pre>
            {isAdmin && selectedEvent.remediationStatus !== 'REVIEWED' && (
              <Button variant="contained" onClick={() => markReviewed.mutate(selectedEvent.id)}>
                Mark Reviewed
              </Button>
            )}
          </Stack>
        )}
      </AccessibleModal>
    </Stack>
  );
};
