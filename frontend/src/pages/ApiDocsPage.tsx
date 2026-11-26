import React from 'react';
import { Alert, Button, Card, CardContent, Stack, Typography } from '@mui/material';
import OpenInNewIcon from '@mui/icons-material/OpenInNew';

export const ApiDocsPage: React.FC = () => {
  return (
    <Stack spacing={3}>
      <Alert severity="info">
        Interactive OpenAPI 3 / Swagger UI is served directly over HTTPS (TLS 1.3) via Nginx in development mode and configurable/restricted in production.
      </Alert>

      <Card>
        <CardContent>
          <Typography variant="h3" gutterBottom>
            Swagger UI &amp; OpenAPI Specification Links
          </Typography>
          <Stack direction="row" spacing={2} sx={{ my: 2 }} flexWrap="wrap" useFlexGap>
            <Button variant="contained" endIcon={<OpenInNewIcon />} href="/swagger-ui/index.html" target="_blank" rel="noopener noreferrer">
              Open Swagger UI
            </Button>
            <Button variant="outlined" endIcon={<OpenInNewIcon />} href="/v3/api-docs" target="_blank" rel="noopener noreferrer">
              Download OpenAPI JSON (/v3/api-docs)
            </Button>
          </Stack>

          <Typography variant="h3" sx={{ mt: 3 }} gutterBottom>
            Step-by-Step Swagger Security Verification Guide
          </Typography>
          <ol>
            <li>Execute <code>POST /api/v1/auth/login</code> with demo credentials (<code>customer@securepay.demo</code> or <code>admin@securepay.demo</code>).</li>
            <li>Copy the returned RS256 <code>accessToken</code>.</li>
            <li>Click the <strong>Authorize</strong> button in Swagger UI and paste the token into <code>BearerAuth</code>.</li>
            <li>Verify Customer APIs (<code>GET /api/v1/orders</code>, <code>POST /api/v1/orders</code>) succeed with HTTP 200/201.</li>
            <li>Attempt Admin APIs (<code>GET /api/v1/admin/dashboard</code>) using the Customer token and verify HTTP <strong>403 Forbidden</strong> + generated <code>securityEventId</code>.</li>
            <li>Tamper with a single character in the JWT payload and execute any endpoint to verify HTTP <strong>401 Unauthorized</strong> (<code>JWT_INVALID</code>).</li>
            <li>Submit <code>POST /api/v1/payments/initiate</code> with <code>"amount": 1.00</code> and verify backend enforces the authoritative PostgreSQL total.</li>
          </ol>
        </CardContent>
      </Card>
    </Stack>
  );
};
