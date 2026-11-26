import React, { useState } from 'react';
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  Divider,
  Grid2 as Grid,
  Stack,
  Table,
  TableBody,
  TableCell,
  TableHead,
  TableRow,
  Typography,
} from '@mui/material';
import BugReportIcon from '@mui/icons-material/BugReport';
import VerifiedUserIcon from '@mui/icons-material/VerifiedUser';
import CompareArrowsIcon from '@mui/icons-material/CompareArrows';
import DownloadIcon from '@mui/icons-material/Download';
import PolicyIcon from '@mui/icons-material/Policy';
import { useQuery, useMutation, useQueryClient } from '@tanstack/react-query';
import { useNavigate } from 'react-router-dom';
import axios from 'axios';
import { apiClient, extractApiError } from '../api/client';
import type { LabExecution, LabScenario, PageResponse } from '../types/api';
import { AccessibleModal } from '../components/AccessibleModal';

interface ScenariosResponse {
  vulnerableLabEnabled: boolean;
  vulnerableLabBasePath: string | null;
  scenarios: LabScenario[];
}

export const SecurityLabPage: React.FC = () => {
  const qc = useQueryClient();
  const navigate = useNavigate();
  const [latestResults, setLatestResults] = useState<Record<string, { attack?: LabExecution; secure?: LabExecution }>>({});
  const [compareScenario, setCompareScenario] = useState<LabScenario | null>(null);
  const [vulnerableCompareData, setVulnerableCompareData] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const { data: catalog } = useQuery({
    queryKey: ['lab-scenarios'],
    queryFn: async () => (await apiClient.get<ScenariosResponse>('/lab/scenarios')).data,
  });

  const { data: historyPage } = useQuery({
    queryKey: ['lab-executions'],
    queryFn: async () => (await apiClient.get<PageResponse<LabExecution>>('/lab/executions?size=30')).data,
  });

  const executeMutation = useMutation({
    mutationFn: async ({ testCode, mode }: { testCode: string; mode: 'ATTACK_SIMULATION' | 'SECURE_VALIDATION' }) =>
      (await apiClient.post<LabExecution>('/lab/execute', { testCode, mode })).data,
    onSuccess: (exec) => {
      setErrorMsg(null);
      setLatestResults((prev) => ({
        ...prev,
        [exec.testCode]: {
          ...prev[exec.testCode],
          [exec.mode === 'SECURE_VALIDATION' ? 'secure' : 'attack']: exec,
        },
      }));
      qc.invalidateQueries({ queryKey: ['lab-executions'] });
    },
    onError: (err) => setErrorMsg(extractApiError(err)),
  });

  const runCompare = async (scenario: LabScenario) => {
    setCompareScenario(scenario);
    setVulnerableCompareData(null);
    if (catalog?.vulnerableLabEnabled) {
      try {
        if (scenario.testCode === 'TEST_1_AMOUNT_TAMPERING' || scenario.testCode === 'TEST_5_STATUS_MANIPULATION') {
          const r = await axios.post('/api/lab-vulnerable/payments/pay', { amount: 1.0, status: 'SUCCESS', customerId: 'SYN-CUST-2' });
          setVulnerableCompareData(JSON.stringify(r.data, null, 2));
        } else if (scenario.testCode === 'TEST_6_IDOR_ORDER_PARAM') {
          const r = await axios.get('/api/lab-vulnerable/orders/SYN-ORD-1002');
          setVulnerableCompareData(JSON.stringify(r.data, null, 2));
        } else if (scenario.testCode === 'TEST_4_PRIVILEGE_ESCALATION') {
          const r = await axios.put('/api/lab-vulnerable/profile', { role: 'ADMIN' });
          setVulnerableCompareData(JSON.stringify(r.data, null, 2));
        }
      } catch {
        setVulnerableCompareData('Isolated vulnerable lab endpoint unavailable.');
      }
    }
  };

  const exportReport = async () => {
    try {
      const res = await apiClient.get('/lab/report');
      const blob = new Blob([JSON.stringify(res.data, null, 2)], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `securepay-lab-report-${Date.now()}.json`;
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      setErrorMsg(extractApiError(err));
    }
  };

  return (
    <Stack spacing={3}>
      <Alert severity="info">
        <strong>Interactive Attack &amp; Defense Testing Environment:</strong> Execute all 8 browser/API tampering scenarios using synthetic data. Every secure defense logs a verifiable <code>SEC-*</code> security event in PostgreSQL.
      </Alert>

      {errorMsg && <Alert severity="error" onClose={() => setErrorMsg(null)}>{errorMsg}</Alert>}

      <Stack direction="row" spacing={1.5} flexWrap="wrap" useFlexGap>
        <Button
          variant="contained"
          startIcon={<BugReportIcon />}
          onClick={async () => {
            for (const s of catalog?.scenarios || []) {
              await executeMutation.mutateAsync({ testCode: s.testCode, mode: 'ATTACK_SIMULATION' });
            }
          }}
        >
          Run All 8 Attack Simulations
        </Button>
        <Button variant="outlined" startIcon={<PolicyIcon />} onClick={() => navigate('/audit')}>
          View Audit Log
        </Button>
        <Button variant="outlined" color="secondary" startIcon={<DownloadIcon />} onClick={exportReport}>
          Export Test Report (JSON)
        </Button>
      </Stack>

      <Grid container spacing={2.5}>
        {(catalog?.scenarios || []).map((scenario) => {
          const result = latestResults[scenario.testCode];
          const latest = result?.attack || result?.secure;
          return (
            <Grid key={scenario.testCode} size={{ xs: 12, lg: 6 }}>
              <Card sx={{ height: '100%', display: 'flex', flexDirection: 'column' }}>
                <CardContent sx={{ flexGrow: 1 }}>
                  <Stack spacing={1.5}>
                    <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 1 }}>
                      <Typography variant="h3">{scenario.name}</Typography>
                      {latest && (
                        <Chip
                          size="small"
                          label={latest.passed ? 'DEFENSE PASSED' : 'FAILED'}
                          color={latest.passed ? 'success' : 'error'}
                          sx={{ fontWeight: 700 }}
                        />
                      )}
                    </Box>
                    <Typography variant="body2" color="text.secondary">
                      {scenario.description}
                    </Typography>

                    <Grid container spacing={1}>
                      <Grid size={{ xs: 12, sm: 6 }}>
                        <Typography variant="caption" fontWeight={700}>Original Request</Typography>
                        <pre className="code-block">{scenario.originalRequest}</pre>
                      </Grid>
                      <Grid size={{ xs: 12, sm: 6 }}>
                        <Typography variant="caption" fontWeight={700} color="error.main">Modified / Tampered Request</Typography>
                        <pre className="code-block">{scenario.modifiedRequest}</pre>
                      </Grid>
                    </Grid>

                    <Typography variant="caption" color="text.secondary">
                      <strong>Expected Backend Defense:</strong> {scenario.expectedBehavior}
                    </Typography>

                    {latest && (
                      <Box sx={{ p: 1.5, bgcolor: '#f8fafc', borderRadius: 2, border: '1px solid #cbd5e1' }}>
                        <Stack direction="row" spacing={1} alignItems="center" flexWrap="wrap" sx={{ mb: 1 }}>
                          <Chip size="small" label={`HTTP ${latest.actualHttpStatus}`} color={latest.actualHttpStatus >= 400 ? 'warning' : 'primary'} />
                          <Chip size="small" label={latest.mode} variant="outlined" />
                          {latest.securityEventRef && <Chip size="small" label={`Event: ${latest.securityEventRef}`} color="error" variant="outlined" />}
                          <Typography variant="caption" color="text.secondary">
                            {new Date(latest.createdAt).toLocaleTimeString()}
                          </Typography>
                        </Stack>
                        <Typography variant="body2" fontWeight={600} sx={{ mb: 0.75 }}>
                          {latest.validationResult}
                        </Typography>
                        <pre className="code-block">{latest.actualResponseJson}</pre>
                      </Box>
                    )}

                    <Divider />
                    <Stack direction="row" spacing={1} flexWrap="wrap" useFlexGap>
                      <Button
                        size="small"
                        variant="contained"
                        color="error"
                        startIcon={<BugReportIcon />}
                        disabled={executeMutation.isPending}
                        onClick={() => executeMutation.mutate({ testCode: scenario.testCode, mode: 'ATTACK_SIMULATION' })}
                      >
                        Run Attack Simulation
                      </Button>
                      <Button
                        size="small"
                        variant="contained"
                        color="success"
                        startIcon={<VerifiedUserIcon />}
                        disabled={executeMutation.isPending}
                        onClick={() => executeMutation.mutate({ testCode: scenario.testCode, mode: 'SECURE_VALIDATION' })}
                      >
                        Run Secure Validation
                      </Button>
                      <Button size="small" variant="outlined" startIcon={<CompareArrowsIcon />} onClick={() => runCompare(scenario)}>
                        Compare Results
                      </Button>
                    </Stack>
                  </Stack>
                </CardContent>
              </Card>
            </Grid>
          );
        })}
      </Grid>

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>
            Recent Lab Execution Ledger
          </Typography>
          <div tabIndex={0} role="region" aria-label="Lab test execution history" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">Persisted lab test execution results</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Execution Ref</TableCell>
                  <TableCell scope="col">Test</TableCell>
                  <TableCell scope="col">Mode</TableCell>
                  <TableCell scope="col">HTTP</TableCell>
                  <TableCell scope="col">Security Event</TableCell>
                  <TableCell scope="col">Result</TableCell>
                  <TableCell scope="col">Timestamp</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {(historyPage?.content || []).map((ex) => (
                  <TableRow key={ex.id}>
                    <TableCell><strong>{ex.executionReference}</strong></TableCell>
                    <TableCell>{ex.testName}</TableCell>
                    <TableCell>{ex.mode}</TableCell>
                    <TableCell>{ex.actualHttpStatus}</TableCell>
                    <TableCell>{ex.securityEventRef || '—'}</TableCell>
                    <TableCell>
                      <Chip size="small" label={ex.passed ? 'PASS' : 'FAIL'} color={ex.passed ? 'success' : 'error'} />
                    </TableCell>
                    <TableCell>{new Date(ex.createdAt).toLocaleString()}</TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>

      <AccessibleModal
        open={Boolean(compareScenario)}
        title={`Compare Secure vs Vulnerable: ${compareScenario?.name || ''}`}
        onClose={() => setCompareScenario(null)}
      >
        {compareScenario && (
          <Stack spacing={2}>
            <Box>
              <Typography variant="subtitle2" color="success.main" fontWeight={700}>
                Environment A — Secure Application Defense
              </Typography>
              <Typography variant="body2" sx={{ mb: 1 }}>{compareScenario.expectedBehavior}</Typography>
              <pre className="code-block">
                {latestResults[compareScenario.testCode]?.attack?.actualResponseJson || 'Run Attack Simulation first to inspect live server response.'}
              </pre>
            </Box>
            <Divider />
            <Box>
              <Typography variant="subtitle2" color="error.main" fontWeight={700}>
                Environment B — Isolated Vulnerable Lab (/api/lab-vulnerable/**)
              </Typography>
              {catalog?.vulnerableLabEnabled ? (
                <pre className="code-block">{vulnerableCompareData || 'No vulnerable counterpart for this scenario.'}</pre>
              ) : (
                <Alert severity="success">
                  Isolated Vulnerable Lab is <strong>DISABLED</strong> by default (<code>LAB_VULNERABLE_MODE=false</code>). Start locally with <code>LAB_VULNERABLE_MODE=true</code> in dev mode only to compare side-by-side against synthetic mock endpoints.
                </Alert>
              )}
            </Box>
          </Stack>
        )}
      </AccessibleModal>
    </Stack>
  );
};
