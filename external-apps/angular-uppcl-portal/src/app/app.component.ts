import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';

interface Consumer {
  accountNumber: string;
  discomCode: string;
  discomName: string;
  divisionName: string;
  subdivisionName: string;
  consumerName: string;
  tariffCategory: string;
  sanctionedLoadKw: number;
  meterType: 'POSTPAID' | 'PREPAID';
  meterNumber: string;
  billNumber?: string;
  billAmount?: number;
  latePaymentSurcharge: number;
  billStatus?: string;
  currentBalance?: number;
  minRechargeAmount: number;
  maxRechargeAmount: number;
  lastStsToken?: string;
}

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <header class="header">
      <div>
        <h1>UPPCL Consumer Bill &amp; Smart Prepaid Portal — External Angular 19 App</h1>
        <p>Integrated with SecurePay Integrity Lab via Server-Side BFF HMAC-SHA256 Signed Webhooks (Client ID: UPPCL-ANGULAR-PORTAL)</p>
      </div>
      <div>
        <span class="badge">Angular 19 Standalone</span>
        <a href="/" style="color:#fff;margin-left:12px;font-size:0.85rem;font-weight:600;">SecurePay Console</a>
        <a href="/php-portal/" style="color:#fde68a;margin-left:12px;font-size:0.85rem;font-weight:600;">Switch to PHP Portal</a>
      </div>
    </header>

    <main class="container">
      <div class="alert alert-info">
        <strong>Security Pattern (BFF):</strong> This Angular SPA never holds the HMAC webhook secret in browser JavaScript.
        Instead, its Node BFF signs <code>POST /api/v1/integrations/webhooks/create-order-payment</code> server-side.
        Try toggling <strong>Simulate Client Tampering (₹1)</strong> below to prove SecurePay still enforces the authoritative UPPCL bill + configured taxes!
      </div>

      <div class="card">
        <div class="tabs">
          <button class="tab-btn" [class.active]="selectedDiscom() === ''" (click)="selectDiscom('')">All 5 DISCOMs (125)</button>
          <button *ngFor="let d of discoms" class="tab-btn" [class.active]="selectedDiscom() === d" (click)="selectDiscom(d)">
            {{ d }} (25)
          </button>
        </div>

        <div class="filters">
          <select [(ngModel)]="meterFilter" (ngModelChange)="loadConsumers()">
            <option value="">All Meters (Postpaid &amp; Prepaid)</option>
            <option value="POSTPAID">Postpaid Only (10 / DISCOM)</option>
            <option value="PREPAID">Prepaid Only (15 / DISCOM)</option>
          </select>
          <input type="text" [(ngModel)]="searchTerm" (ngModelChange)="loadConsumers()" placeholder="Search account no, name, division..." style="min-width:260px;">
          <button class="btn btn-outline" (click)="loadConsumers()">Refresh</button>
          <span style="margin-left:auto;font-size:0.85rem;font-weight:600;">Showing {{ consumers().length }} of {{ totalCount() }} consumers</span>
        </div>

        <div style="overflow-x:auto;max-height:360px;">
          <table>
            <thead>
              <tr>
                <th>Account No</th>
                <th>DISCOM / Division</th>
                <th>Consumer</th>
                <th>Meter Type</th>
                <th>Due / Balance</th>
                <th>Status / Token</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              <tr *ngFor="let c of consumers()">
                <td><strong>{{ c.accountNumber }}</strong></td>
                <td><strong>{{ c.discomCode }}</strong><br><small>{{ c.divisionName }}</small></td>
                <td>{{ c.consumerName }}<br><small>{{ c.tariffCategory }} ({{ c.sanctionedLoadKw }} kW)</small></td>
                <td>
                  <span class="pill" [ngClass]="c.meterType === 'POSTPAID' ? 'pill-post' : 'pill-pre'">{{ c.meterType }}</span>
                </td>
                <td>
                  <ng-container *ngIf="c.meterType === 'POSTPAID'">
                    Bill: <strong>₹{{ ((c.billAmount || 0) + (c.latePaymentSurcharge || 0)).toFixed(2) }}</strong>
                  </ng-container>
                  <ng-container *ngIf="c.meterType === 'PREPAID'">
                    Bal: <strong [style.color]="(c.currentBalance || 0) < 0 ? '#b91c1c' : '#15803d'">₹{{ (c.currentBalance || 0).toFixed(2) }}</strong>
                  </ng-container>
                </td>
                <td>
                  <span *ngIf="c.meterType === 'POSTPAID'" class="pill" [ngClass]="c.billStatus === 'PAID' ? 'pill-paid' : 'pill-unpaid'">
                    {{ c.billStatus }}
                  </span>
                  <small *ngIf="c.meterType === 'PREPAID'">{{ c.lastStsToken || 'Ready for recharge' }}</small>
                </td>
                <td>
                  <button class="btn btn-primary" (click)="selectConsumer(c)">Select</button>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <div class="grid-2">
        <div class="card">
          <h2 style="margin-top:0;font-size:1.1rem;">Webhook Checkout &amp; Tamper Simulator</h2>
          <div *ngIf="!selectedConsumer()" class="alert alert-info">Select any UPPCL consumer above to fetch their authoritative bill/tax breakdown and pay via SecurePay webhook.</div>

          <div *ngIf="selectedConsumer() as sc">
            <p><strong>{{ sc.consumerName }}</strong> — A/C <code>{{ sc.accountNumber }}</code> ({{ sc.discomCode }} / {{ sc.divisionName }})</p>
            <p>Meter: <strong>{{ sc.meterType }}</strong> ({{ sc.meterNumber }})</p>

            <div *ngIf="billDetail()?.taxCalculation as tc" class="alert alert-info">
              <strong>Authoritative Server Breakdown:</strong><br>
              Principal: ₹{{ tc.principalAmount.toFixed(2) }} | Configured Taxes: ₹{{ tc.totalTaxAmount.toFixed(2) }} |
              <strong>Grand Total: ₹{{ tc.grandTotal.toFixed(2) }}</strong>
              <ul style="margin:6px 0 0 18px;padding:0;" *ngIf="tc.taxLines?.length">
                <li *ngFor="let t of tc.taxLines">{{ t.taxName }} ({{ t.calculationType === 'FLAT' ? '₹' + t.rate : t.rate + '%' }}): ₹{{ t.amount.toFixed(2) }}</li>
              </ul>
            </div>

            <div *ngIf="sc.meterType === 'PREPAID'" style="margin-bottom:12px;">
              <label style="display:block;font-weight:600;margin-bottom:4px;">Prepaid Recharge Amount (₹100 – ₹50,000):</label>
              <input type="number" [(ngModel)]="rechargeAmount" min="1" step="50" style="padding:8px;width:200px;border:1px solid #cbd5e1;border-radius:6px;">
            </div>

            <label style="display:flex;align-items:center;gap:8px;margin-bottom:14px;font-weight:600;color:#991b1b;">
              <input type="checkbox" [(ngModel)]="tamperToOneRupee">
              Simulate Browser/DevTools Amount Tampering (send ₹1.00 instead of authoritative amount)
            </label>

            <div style="display:flex;gap:10px;flex-wrap:wrap;margin-bottom:12px;">
              <button class="btn btn-primary" (click)="initiateWebhookPayment()" [disabled]="busy()">
                1. Create Order &amp; Payment (Signed Webhook)
              </button>
              <button *ngIf="lastPaymentRef()" class="btn btn-success" (click)="completePayment(false)" [disabled]="busy()">
                2. Authorize &amp; Settle Payment
              </button>
              <button *ngIf="lastPaymentRef()" class="btn btn-danger" (click)="completePayment(true)" [disabled]="busy()">
                Test: Spoof Unsigned SUCCESS
              </button>
            </div>

            <div *ngIf="statusBanner()" class="alert" [ngClass]="'alert-' + statusBanner()!.kind">
              {{ statusBanner()!.text }}
            </div>

            <pre *ngIf="lastResponseJson()">{{ lastResponseJson() }}</pre>
          </div>
        </div>

        <div class="card">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
            <h2 style="margin:0;font-size:1.1rem;">Received Outbound Webhooks (HMAC Verified)</h2>
            <button class="btn btn-outline" (click)="loadCallbacks()">Refresh Callbacks</button>
          </div>
          <p style="font-size:0.82rem;color:#475569;margin-top:0;">
            When SecurePay completes settlement, it pushes an outbound signed POST callback to <code>/angular-portal/bff/callback</code>.
          </p>
          <div *ngIf="callbacks().length === 0" class="alert alert-info">No outbound callbacks received yet. Complete a payment on the left to observe live delivery.</div>
          <div *ngFor="let cb of callbacks()" style="border:1px solid #cbd5e1;border-radius:8px;padding:10px;margin-bottom:10px;background:#f8fafc;">
            <div style="display:flex;justify-content:space-between;font-size:0.8rem;margin-bottom:6px;">
              <strong>{{ cb.event }} — {{ cb.payload?.paymentReference }}</strong>
              <span class="pill" [ngClass]="cb.signatureValid ? 'pill-paid' : 'pill-unpaid'">
                {{ cb.signatureValid ? 'HMAC VALID' : 'INVALID SIG' }}
              </span>
            </div>
            <div style="font-size:0.82rem;">
              A/C: <code>{{ cb.payload?.accountNumber }}</code> ({{ cb.payload?.discomCode }}) |
              Paid: <strong>₹{{ cb.payload?.authoritativeAmount }}</strong>
              <span *ngIf="cb.payload?.stsToken"> | STS Token: <code>{{ cb.payload.stsToken }}</code></span>
            </div>
          </div>
        </div>
      </div>
    </main>
  `,
})
export class AppComponent implements OnInit {
  discoms = ['DVVNL', 'MVVNL', 'PVVNL', 'PUVVNL', 'KESCO'];
  selectedDiscom = signal('');
  meterFilter = '';
  searchTerm = '';
  consumers = signal<Consumer[]>([]);
  totalCount = signal(0);
  selectedConsumer = signal<Consumer | null>(null);
  billDetail = signal<any>(null);
  rechargeAmount = 500;
  tamperToOneRupee = false;
  busy = signal(false);
  lastPaymentRef = signal<string | null>(null);
  lastResponseJson = signal<string | null>(null);
  statusBanner = signal<{ kind: string; text: string } | null>(null);
  callbacks = signal<any[]>([]);

  ngOnInit() {
    this.loadConsumers();
    this.loadCallbacks();
  }

  selectDiscom(code: string) {
    this.selectedDiscom.set(code);
    this.loadConsumers();
  }

  async loadConsumers() {
    const params = new URLSearchParams({ size: '125' });
    if (this.selectedDiscom()) params.set('discom', this.selectedDiscom());
    if (this.meterFilter) params.set('meterType', this.meterFilter);
    if (this.searchTerm.trim()) params.set('search', this.searchTerm.trim());
    const res = await fetch(`/api/v1/integrations/uppcl/consumers?${params}`);
    const data = await res.json();
    this.consumers.set(data.content || []);
    this.totalCount.set(data.totalElements || 0);
  }

  async selectConsumer(c: Consumer) {
    this.selectedConsumer.set(c);
    this.lastPaymentRef.set(null);
    this.lastResponseJson.set(null);
    this.statusBanner.set(null);
    const res = await fetch(`/api/v1/integrations/uppcl/consumers/${c.accountNumber}`);
    this.billDetail.set(await res.json());
  }

  async initiateWebhookPayment() {
    const sc = this.selectedConsumer();
    if (!sc) return;
    this.busy.set(true);
    try {
      const payload: any = { accountNumber: sc.accountNumber };
      if (this.tamperToOneRupee) {
        payload.amount = 1.0;
      } else if (sc.meterType === 'PREPAID') {
        payload.amount = Number(this.rechargeAmount);
      }
      const res = await fetch('/angular-portal/bff/create-order-payment', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(payload),
      });
      const data = await res.json();
      this.lastResponseJson.set(JSON.stringify(data, null, 2));
      if (!res.ok) {
        this.statusBanner.set({ kind: 'error', text: `Blocked by SecurePay (HTTP ${res.status}): ${data.message || 'Rejected'}` });
      } else {
        this.lastPaymentRef.set(data.paymentReference);
        this.statusBanner.set({
          kind: data.tamperingDetected ? 'warn' : 'success',
          text: `${data.message}${data.securityEventId ? ' | Security Event: ' + data.securityEventId : ''}`,
        });
      }
    } finally {
      this.busy.set(false);
    }
  }

  async completePayment(spoof: boolean) {
    const ref = this.lastPaymentRef();
    if (!ref) return;
    this.busy.set(true);
    try {
      const res = await fetch('/angular-portal/bff/complete-payment', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ paymentReference: ref, mode: spoof ? 'SPOOF_UNSIGNED' : 'TRUSTED_MOCK' }),
      });
      const data = await res.json();
      this.lastResponseJson.set(JSON.stringify(data, null, 2));
      if (!res.ok) {
        this.statusBanner.set({ kind: 'warn', text: `Blocked as expected (HTTP ${res.status}): ${data.message}` });
      } else {
        this.statusBanner.set({
          kind: 'success',
          text: `Payment ${data.paymentReference} SETTLED for ₹${data.authoritativeAmount}!${data.stsToken ? ' STS Token: ' + data.stsToken : ''}`,
        });
        await this.loadConsumers();
        await this.loadCallbacks();
      }
    } finally {
      this.busy.set(false);
    }
  }

  async loadCallbacks() {
    try {
      const res = await fetch('/angular-portal/bff/callbacks');
      this.callbacks.set(await res.json());
    } catch {
      this.callbacks.set([]);
    }
  }
}
