# PostgreSQL 17 Entity-Relationship Diagram (19 Tables)
## SecurePay Integrity Lab

![PostgreSQL 17 Entity-Relationship Diagram (19 Tables)](svg/database-er-1.svg)

<details>
<summary>View Mermaid Source</summary>

```mermaid
erDiagram
    users ||--o{ user_roles : has
    roles ||--o{ user_roles : assigned_to
    users ||--o{ refresh_tokens : owns
    users ||--o{ orders : places
    users ||--o{ payments : initiates
    users ||--o{ consent_records : grants
    users ||--o{ privacy_requests : submits
    users ||--o{ login_attempts : attempts
    users ||--o{ audit_events : triggers
    users ||--o{ security_events : involved_in
    users ||--o{ lab_test_executions : runs

    products ||--o{ pricing_history : tracks
    products ||--o{ order_items : referenced_in

    orders ||--|{ order_items : contains
    orders ||--o{ payments : settled_by

    payments ||--o{ payment_events : logs
    payments ||--o{ refunds : refunded_via

    users {
        uuid id PK
        varchar user_code UK
        varchar email UK
        varchar password_hash
        varchar full_name
        varchar phone
        varchar address
        boolean active
        boolean must_change_password
        int failed_login_attempts
        timestamptz locked_until
        timestamptz deleted_at
        timestamptz created_at
        timestamptz updated_at
    }

    roles {
        uuid id PK
        varchar name UK
        varchar description
        timestamptz created_at
    }

    user_roles {
        uuid user_id PK,FK
        uuid role_id PK,FK
        timestamptz assigned_at
    }

    refresh_tokens {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        uuid token_family_id
        boolean revoked
        varchar revoked_reason
        timestamptz expires_at
        timestamptz replaced_by_at
        timestamptz created_at
    }

    products {
        uuid id PK
        varchar product_code UK
        varchar name
        text description
        numeric base_price
        numeric gst_percentage
        boolean active
        timestamptz deleted_at
        timestamptz created_at
        timestamptz updated_at
    }

    pricing_history {
        uuid id PK
        uuid product_id FK
        numeric old_price
        numeric new_price
        numeric old_gst_percentage
        numeric new_gst_percentage
        uuid changed_by FK
        varchar change_reason
        timestamptz created_at
    }

    orders {
        uuid id PK
        varchar order_reference UK
        uuid customer_id FK
        varchar customer_code
        numeric subtotal_amount
        numeric gst_amount
        numeric total_amount
        varchar currency
        varchar status
        timestamptz created_at
        timestamptz updated_at
    }

    order_items {
        uuid id PK
        uuid order_id FK
        uuid product_id FK
        varchar product_code_snapshot
        varchar product_name_snapshot
        numeric unit_price_snapshot
        numeric gst_percentage_snapshot
        int quantity
        numeric line_subtotal
        numeric line_gst_amount
        numeric line_total
        timestamptz created_at
    }

    payments {
        uuid id PK
        varchar payment_reference UK
        uuid order_id FK
        uuid customer_id FK
        varchar provider
        varchar gateway_order_id UK
        varchar gateway_payment_id UK
        numeric authoritative_amount
        varchar currency
        varchar status
        varchar idempotency_key UK
        varchar failure_reason
        boolean reconciled
        timestamptz reconciled_at
        timestamptz created_at
        timestamptz updated_at
    }

    payment_events {
        uuid id PK
        uuid payment_id FK
        varchar event_type
        varchar previous_status
        varchar new_status
        text details
        varchar correlation_id
        timestamptz created_at
    }

    refunds {
        uuid id PK
        varchar refund_reference UK
        uuid payment_id FK
        numeric refund_amount
        varchar reason
        varchar status
        varchar gateway_refund_id
        uuid initiated_by FK
        timestamptz created_at
        timestamptz updated_at
    }

    idempotency_records {
        uuid id PK
        varchar idempotency_key UK
        uuid user_id FK
        varchar endpoint
        varchar request_hash
        int response_status
        text response_body
        timestamptz expires_at
        timestamptz created_at
    }

    consent_records {
        uuid id PK
        uuid user_id FK
        varchar purpose_code
        varchar purpose_description
        varchar consent_version
        varchar status
        varchar collection_channel
        timestamptz granted_at
        timestamptz withdrawn_at
        timestamptz created_at
        timestamptz updated_at
    }

    privacy_requests {
        uuid id PK
        varchar request_reference UK
        uuid user_id FK
        varchar request_type
        varchar status
        text request_details
        text resolution_notes
        boolean legal_retention_hold
        uuid reviewed_by FK
        timestamptz resolved_at
        timestamptz created_at
        timestamptz updated_at
    }

    retention_policies {
        uuid id PK
        varchar data_category UK
        int retention_days
        varchar legal_basis
        boolean auto_delete_allowed
        text description
        timestamptz created_at
        timestamptz updated_at
    }

    audit_events {
        uuid id PK
        varchar event_reference UK
        uuid actor_user_id FK
        varchar actor_code
        varchar action
        varchar entity_type
        varchar entity_id
        varchar correlation_id
        varchar ip_address
        text metadata_json
        timestamptz created_at
    }

    security_events {
        uuid id PK
        varchar event_reference UK
        uuid user_id FK
        varchar user_code
        varchar event_type
        varchar severity
        varchar endpoint
        varchar http_method
        int http_status
        varchar correlation_id
        varchar source_ip
        varchar detection_result
        varchar remediation_status
        text details
        timestamptz created_at
    }

    login_attempts {
        uuid id PK
        varchar email
        uuid user_id FK
        boolean success
        varchar failure_reason
        varchar ip_address
        varchar user_agent
        varchar correlation_id
        timestamptz created_at
    }

    lab_test_executions {
        uuid id PK
        varchar execution_reference UK
        uuid executed_by FK
        varchar test_code
        varchar test_name
        varchar mode
        text original_request_json
        text modified_request_json
        int actual_http_status
        text actual_response_json
        varchar validation_result
        varchar security_event_ref
        boolean passed
        timestamptz created_at
    }
```

</details>
