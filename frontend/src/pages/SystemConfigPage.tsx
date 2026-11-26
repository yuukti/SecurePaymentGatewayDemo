import React from 'react';
import { Card, CardContent, Chip, Stack, Table, TableBody, TableCell, TableHead, TableRow, Typography } from '@mui/material';
import { useQuery } from '@tanstack/react-query';
import { apiClient } from '../api/client';

export const SystemConfigPage: React.FC = () => {
  const { data } = useQuery({
    queryKey: ['system-config'],
    queryFn: async () => (await apiClient.get<Record<string, unknown>>('/system/config')).data,
  });

  return (
    <Stack spacing={2.5}>
      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>
            Active Security Posture &amp; Runtime Configuration
          </Typography>
          <Typography variant="body2" color="text.secondary" sx={{ mb: 2 }}>
            Non-secret runtime parameters verified directly from the Spring Boot backend. Cryptographic signing keys, database passwords, and webhook secrets are never exposed.
          </Typography>
          <div tabIndex={0} role="region" aria-label="System configuration table" className="responsive-table-wrapper">
            <Table size="small">
              <caption className="visually-hidden">System security configuration</caption>
              <TableHead>
                <TableRow>
                  <TableCell scope="col">Control Parameter</TableCell>
                  <TableCell scope="col">Configured Value</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {Object.entries(data || {}).map(([k, v]) => (
                  <TableRow key={k}>
                    <TableCell><strong>{k}</strong></TableCell>
                    <TableCell>
                      {typeof v === 'boolean' ? (
                        <Chip size="small" label={v ? 'ENABLED' : 'DISABLED'} color={k === 'vulnerableLabEnabled' ? (v ? 'warning' : 'success') : 'primary'} />
                      ) : Array.isArray(v) ? (
                        v.join(', ') || 'default'
                      ) : (
                        String(v)
                      )}
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </div>
        </CardContent>
      </Card>
    </Stack>
  );
};
