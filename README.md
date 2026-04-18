# SAP BTP Integration Suite — End-to-End P2P Integration

> **Capstone Project | KIIT University — School of Computer Engineering**
> **Author:** Sombarna Basu &nbsp;|&nbsp; **Roll No.:** 2305497 &nbsp;|&nbsp; **Program:** B.Tech CSE
> **Course:** C_CPE — SAP Integration Suite (SAP Learning Platform) &nbsp;|&nbsp; **April 2026**

---

## Project Classification

| Field | Detail |
|-------|--------|
| **Guidance Option** | Option 2 — End-to-End Scenario (Step-by-Step Process Document) |
| **Topic** | (i) Procure-to-Pay (P2P) — Full Purchasing Cycle |
| **Specialization** | SAP Business Technology Platform (BTP) |
| **Platform** | SAP Integration Suite on SAP BTP Cloud Foundry |

---

## Overview

This repository contains all source artifacts for an **end-to-end Procure-to-Pay (P2P) integration solution** built on **SAP Business Technology Platform (BTP)** using **SAP Integration Suite**.

The integration flow (iFlow) acts as a cloud-native middleware layer that:

1. **Receives** Purchase Order XML payloads from an external vendor portal via a secure HTTPS endpoint
2. **Transforms** the vendor XML into SAP-compatible PurchaseOrder XML using Groovy scripting
3. **Validates** the transformed message against an XSD schema for data integrity
4. **Routes** high-value POs (> INR 5,00,000) through an approval notification branch
5. **Forwards** the validated PO to SAP S/4HANA via the standard OData v2 API (`API_PURCHASEORDER_PROCESS_SRV`)
6. **Handles** errors via a dedicated Exception Subprocess with structured JSON error responses

### Fictitious Company: KIIT Corporation

| SAP Org Element | Value | Description |
|-----------------|-------|-------------|
| Company Code | `1000` | KIIT Corporation |
| Plant | `1100` | KIIT Manufacturing Plant — Bhubaneswar |
| Purchasing Org | `1000` | Central Purchasing Organisation |
| Purchasing Group | `001` | Electronics & IT Components |
| Vendor | `V-1001` | TechSupply Pvt. Ltd. |
| Material | `MAT-001` | Laptop Dell Latitude 5550 |
| Default PO Type | `NB` | Normal Bestellung (Standard PO) |

---

## Repository Structure

```
sap-p2p-integration/
│
├── src/
│   ├── scripts/
│   │   ├── TransformVendorXML.groovy       # Core XML transformation (iFlow Step 3)
│   │   └── HandleException.groovy          # Exception subprocess error handler
│   │
│   ├── schemas/
│   │   └── PurchaseOrder.xsd               # XSD schema for XML Validator step
│   │
│   ├── payloads/
│   │   ├── sample-vendor-payload.xml       # Sample vendor portal input payload
│   │   └── expected-sap-po-output.xml      # Expected SAP PO XML after transformation
│   │
│   └── postman/
│       └── P2P-iFlow-Tests.postman_collection.json   # 5 Postman test cases
│
├── config/
│   └── iflow-config.yml                    # Full iFlow configuration reference
│
├── docs/
│   └── screenshots/                        # SAP Integration Suite screenshots
│
├── .github/
│   └── workflows/
│       └── test-iflow.yml                  # GitHub Actions CI pipeline (Newman)
│
├── .gitignore
└── README.md
```

---

## P2P Workflow

```
┌──────────────────┐      HTTP POST       ┌───────────────────────────────────────────────┐
│   Vendor Portal  │ ──── XML Payload ──► │           SAP BTP Integration Suite           │
│  (Source System) │                      │                                               │
└──────────────────┘                      │  [HTTP Sender] → [Content Modifier]           │
                                          │       → [Groovy Transform]                    │
                                          │       → [XML Validator]                       │
                                          │       → [Router (PO Value)]                   │
                                          │       → [OData Receiver]                      │
                                          └──────────────────┬────────────────────────────┘
                                                             │  OData POST
                                                             ▼
                                                  ┌─────────────────────┐
                                                  │   SAP S/4HANA       │
                                                  │  PO Created ✓       │
                                                  │  PO No. 4500012345  │
                                                  └─────────────────────┘
```

### Full P2P Business Process

| Stage | Business Activity | System Action |
|-------|-------------------|---------------|
| **1 — PR** | Dept raises Purchase Requisition | Vendor portal sends XML via HTTP POST |
| **2 — PO** | iFlow transforms & forwards to SAP | PO created in S/4HANA (`ME21N` equivalent) |
| **3 — GR** | Warehouse confirms goods receipt | GR posted against PO (future scope) |
| **4 — IV** | 3-way match: PO = GR = Invoice | Invoice verification (MIRO) (future scope) |
| **5 — Payment** | Finance approves payment run | F110 payment program (future scope) |
| **6 — FI Posting** | Accounting document generated | Dr Vendor Payables / Cr Bank Account |

---

## Source Files

### `src/scripts/TransformVendorXML.groovy`
The core transformation script. Called by the Groovy Script step in the iFlow.

**What it does:**
- Reads vendor XML using `XmlSlurper`
- Extracts: `VendorID`, `OrderDate`, `ReferenceNumber`, `MaterialCode`, `Qty`, `PlantCode`, `UnitPrice`, `Currency`
- Applies SAP default values: `CompanyCode=1000`, `DocumentType=NB`, `PurchasingOrg=1000`, `StorageLocation=0001`
- Rebuilds message as SAP PurchaseOrder XML using `StreamingMarkupBuilder`
- Sets `processed=true`, `vendorRef`, and `poValue` exchange properties

**Field Mapping:**

| Vendor XML Field | SAP PO XML Field | Default Value |
|-----------------|-----------------|---------------|
| `VendorID` | `Vendor` | (from payload) |
| `OrderDate` | `DocumentDate` | (from payload) |
| `Item/MaterialCode` | `Item/Material` | (from payload) |
| `Item/Qty` | `Item/Quantity` | (from payload) |
| `Item/PlantCode` | `Item/Plant` | (from payload) |
| `Item/UnitPrice` | `Item/NetPriceAmount` | (from payload) |
| *(not in vendor XML)* | `CompanyCode` | `1000` |
| *(not in vendor XML)* | `DocumentType` | `NB` |
| *(not in vendor XML)* | `StorageLocation` | `0001` |
| *(not in vendor XML)* | `PurchasingOrganization` | `1000` |

### `src/scripts/HandleException.groovy`
Exception handler for the iFlow's Exception Subprocess.

**What it does:**
- Extracts exception class and message from the CamelExceptionCaught property
- Classifies the error: `SCHEMA_VALIDATION_ERROR`, `TRANSFORMATION_ERROR`, `HTTP_CONNECTIVITY_ERROR`, `SAP_S4HANA_ERROR`
- Builds a structured JSON error response with error category, message, vendor reference, and timestamp
- Sets `Content-Type: application/json` and HTTP response code `500`

**Sample error response:**
```json
{
  "status": "ERROR",
  "errorCategory": "TRANSFORMATION_ERROR",
  "errorMessage": "Missing required field: VendorID",
  "vendorReference": "VREF-2026-0042",
  "timestamp": "2026-04-21T10:30:00Z",
  "system": "SAP BTP Integration Suite — P2P iFlow",
  "hint": "Check SAP Integration Suite Monitor > Message Processing Logs for full trace"
}
```

### `src/schemas/PurchaseOrder.xsd`
XSD schema for validating the Groovy-transformed SAP PurchaseOrder XML.

**Validates:**
- Mandatory fields: `CompanyCode`, `DocumentType`, `Vendor`, `DocumentDate`, `Item`
- Format constraints: `CompanyCode` = 4 alphanumeric chars, `DocumentType` ∈ {NB, FO, UB, ZNB}
- Value constraints: `Quantity` > 0, `NetPriceAmount` > 0, `DocumentCurrency` = 3 uppercase letters

### `src/payloads/`
- **`sample-vendor-payload.xml`** — Use as Postman request body for testing
- **`expected-sap-po-output.xml`** — Expected output after Groovy transformation

---

## Setup & Deployment Guide

### Prerequisites

| Requirement | Details |
|-------------|---------|
| SAP BTP Account | Trial or licensed account at [cockpit.btp.cloud.sap](https://cockpit.btp.cloud.sap) |
| Integration Suite Subscription | Status must be **Active** |
| SAP S/4HANA Instance | With `API_PURCHASEORDER_PROCESS_SRV` enabled |
| Postman | v10+ desktop app for testing |

### Step 1 — Activate Integration Suite on SAP BTP

1. Log in to [SAP BTP Cockpit](https://cockpit.btp.cloud.sap)
2. Navigate to your sub-account → **Services → Service Marketplace**
3. Search for **Integration Suite** → Click **Create**
4. Wait for subscription status to become **Active**
5. Click **Go to Application** to open the Integration Suite Launchpad

### Step 2 — Create Integration Package

1. Open **Design** workspace in the Integration Suite Launchpad
2. Click **Create** → Fill in:
   - **Name:** `Capstone Project Integration Package`
   - **Short Description:** `P2P Capstone Integration`
   - **Version:** `1.0`
3. Click **Save**

### Step 3 — Create and Configure iFlow

1. Inside the package → **Artifacts → Add → Integration Flow**
2. Name it `P2P_VendorPO_Integration`
3. Open the iFlow canvas and add the following steps (left to right):
   - **HTTP Sender Adapter** → path: `/p2p-vendor-po`, method: POST, auth: Basic
   - **Content Modifier** → set headers and properties (see `config/iflow-config.yml`)
   - **Groovy Script** → upload `TransformVendorXML.groovy`, function: `processData`
   - **XML Validator** → upload `PurchaseOrder.xsd`
   - **Router** → condition: `${property.poValue} > 500000` for high-value branch
   - **OData Receiver Adapter** → service: `API_PURCHASEORDER_PROCESS_SRV`, entity: `A_PurchaseOrder`
   - **Exception Subprocess** → add Groovy Script with `HandleException.groovy`

### Step 4 — Configure Security Material

In SAP Integration Suite → **Monitor → Security Material → Add**:

```
Alias: VendorPortalCredentials
Type:  User Credentials
User:  <your BTP service user>
Pass:  <your password>

Alias: S4HANA_SystemCredentials
Type:  User Credentials
User:  <S/4HANA technical user with MM-PUR authorizations>
Pass:  <password>
```

### Step 5 — Deploy iFlow

1. Click **Deploy** in the iFlow editor
2. Navigate to **Monitor → Manage Integration Content**
3. Confirm iFlow status is **Started**
4. Copy the **Endpoint URL** from the Endpoints tab

### Step 6 — Test with Postman

1. Import `src/postman/P2P-iFlow-Tests.postman_collection.json` into Postman
2. Set collection variables:
   - `baseUrl` → paste the endpoint URL from Step 5
   - `username` → your BTP service user
   - `password` → your password
3. Run the collection — all 5 tests should pass ✓

---

## Running Tests Locally (Newman)

```bash
# Install Newman
npm install -g newman newman-reporter-htmlextra

# Run the full test suite
newman run src/postman/P2P-iFlow-Tests.postman_collection.json \
  --env-var "baseUrl=https://<your-tenant>.it-cpi.cfapps.<region>.hana.ondemand.com/http/p2p-vendor-po" \
  --env-var "username=<btp-user>" \
  --env-var "password=<password>"  \
  --reporters cli,htmlextra         \
  --reporter-htmlextra-export docs/test-report.html
```

---

## CI/CD Pipeline

The `.github/workflows/test-iflow.yml` pipeline runs automatically on:
- Every push to `main` or `develop`
- Every pull request targeting `main`
- Manual trigger via GitHub Actions tab

**Required GitHub Secrets:**

| Secret | Description |
|--------|-------------|
| `IFLOW_BASE_URL` | Full iFlow HTTPS endpoint URL |
| `BTP_USERNAME` | SAP BTP service user username |
| `BTP_PASSWORD` | SAP BTP service user password |

**Pipeline steps:** Checkout → Install Newman → Validate project structure → Run Postman tests → Validate XSD syntax → Validate XML payloads → Upload HTML test report as artifact

---

## Technology Stack

| Technology | Version | Role |
|------------|---------|------|
| SAP BTP | Cloud Foundry | Platform hosting all services |
| SAP Integration Suite | Standard Edition | iFlow design, deployment, monitoring |
| SAP Cloud Integration (CPI) | Embedded | iFlow runtime engine |
| Groovy | 2.4 (CPI embedded) | XML transformation and error handling |
| HTTP Adapter | REST/HTTPS | Vendor portal → iFlow connectivity |
| OData Adapter | v2 | iFlow → SAP S/4HANA connectivity |
| SAP S/4HANA OData API | `API_PURCHASEORDER_PROCESS_SRV` | PO creation in ERP |
| XSD (W3C) | 1.1 | Message schema validation |
| Postman | v10+ | API testing |
| Newman | CLI | Automated test runner |
| GitHub Actions | Latest | CI/CD pipeline |

---

## Future Improvements

- [ ] **OAuth 2.0 Authentication** — Replace Basic Auth with token-based security
- [ ] **Goods Receipt Automation** — Add GR confirmation iFlow (Stage 3 of P2P)
- [ ] **Invoice Verification** — Automate MIRO-equivalent 3-way match validation
- [ ] **Real-Time Monitoring Dashboard** — SAP Cloud ALM integration
- [ ] **Multi-Vendor Format Support** — Dynamic routing per vendor XML schema
- [ ] **AI Anomaly Detection** — SAP AI Core for suspicious PO pattern flagging
- [ ] **Async Processing** — SAP Advanced Event Mesh for decoupled PO submission

---

## References

- [SAP Integration Suite Documentation](https://help.sap.com/docs/integration-suite)
- [SAP BTP Cockpit](https://cockpit.btp.cloud.sap)
- [SAP API Hub — API_PURCHASEORDER_PROCESS_SRV](https://api.sap.com/api/API_PURCHASEORDER_PROCESS_SRV)
- [Apache Groovy 2.4 Documentation](https://groovy-lang.org/documentation.html)
- [Postman Learning Center](https://learning.postman.com/docs)

---

*KIIT University — School of Computer Engineering | SAP BTP Capstone Project | April 2026*
