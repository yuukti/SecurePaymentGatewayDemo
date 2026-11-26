export interface UserSessionInfo {
  id: string;
  userCode: string;
  email: string;
  fullName: string;
  roles: string[];
  mustChangePassword: boolean;
  accessTokenExpiresAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresAt: string;
  user: UserSessionInfo;
}

export interface UserRecord {
  id: string;
  userCode: string;
  email: string;
  fullName: string;
  phone?: string;
  address?: string;
  active: boolean;
  mustChangePassword: boolean;
  failedLoginAttempts: number;
  lockedUntil?: string;
  roles: string[];
  createdAt: string;
  updatedAt: string;
}

export interface Product {
  id: string;
  productCode: string;
  name: string;
  description: string;
  basePrice: number;
  gstPercentage: number;
  active: boolean;
  createdAt: string;
  updatedAt: string;
}

export interface PricingHistory {
  id: string;
  productId: string;
  oldPrice: number;
  newPrice: number;
  oldGstPercentage: number;
  newGstPercentage: number;
  changeReason?: string;
  createdAt: string;
}

export interface OrderItem {
  id: string;
  productId: string;
  productCodeSnapshot: string;
  productNameSnapshot: string;
  unitPriceSnapshot: number;
  gstPercentageSnapshot: number;
  quantity: number;
  lineSubtotal: number;
  lineGstAmount: number;
  lineTotal: number;
}

export interface OrderRecord {
  id: string;
  orderReference: string;
  customerId: string;
  customerCode: string;
  subtotalAmount: number;
  gstAmount: number;
  totalAmount: number;
  currency: string;
  status: string;
  createdAt: string;
  items: OrderItem[];
}

export interface PaymentRecord {
  id: string;
  paymentReference: string;
  orderId: string;
  customerId: string;
  provider: string;
  gatewayOrderId: string;
  gatewayPaymentId?: string;
  authoritativeAmount: number;
  currency: string;
  status: string;
  idempotencyKey: string;
  failureReason?: string;
  reconciled: boolean;
  reconciledAt?: string;
  createdAt: string;
  updatedAt: string;
}

export interface SecurityEvent {
  id: string;
  eventReference: string;
  userId?: string;
  userCode?: string;
  eventType: string;
  severity: string;
  endpoint: string;
  httpMethod: string;
  httpStatus: number;
  correlationId?: string;
  sourceIp?: string;
  detectionResult: string;
  remediationStatus: string;
  details?: string;
  createdAt: string;
}

export interface AuditEvent {
  id: string;
  eventReference: string;
  actorCode?: string;
  action: string;
  entityType: string;
  entityId?: string;
  correlationId?: string;
  ipAddress?: string;
  metadataJson?: string;
  createdAt: string;
}

export interface LoginAttempt {
  id: string;
  email: string;
  success: boolean;
  failureReason?: string;
  ipAddress?: string;
  correlationId?: string;
  createdAt: string;
}

export interface LabScenario {
  testCode: string;
  name: string;
  description: string;
  originalRequest: string;
  modifiedRequest: string;
  expectedBehavior: string;
}

export interface LabExecution {
  id: string;
  executionReference: string;
  testCode: string;
  testName: string;
  mode: string;
  originalRequestJson: string;
  modifiedRequestJson: string;
  actualHttpStatus: number;
  actualResponseJson: string;
  validationResult: string;
  securityEventRef?: string;
  passed: boolean;
  createdAt: string;
}

export interface ConsentRecord {
  id: string;
  userId: string;
  purposeCode: string;
  purposeDescription: string;
  consentVersion: string;
  status: string;
  collectionChannel: string;
  grantedAt: string;
  withdrawnAt?: string;
}

export interface PrivacyRequestRecord {
  id: string;
  requestReference: string;
  userId: string;
  requestType: string;
  status: string;
  requestDetails: string;
  resolutionNotes?: string;
  legalRetentionHold: boolean;
  createdAt: string;
  resolvedAt?: string;
}

export interface RetentionPolicy {
  id: string;
  dataCategory: string;
  retentionDays: number;
  legalBasis: string;
  autoDeleteAllowed: boolean;
  description: string;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}
