# Cash & Cheque Collection Settlement — Master Specification & Project Plan (Updated 2026-11-25)

> **Reference Context**: This permanent reference document in `docs/` consolidates the earlier discussion in [`docs/cms_cash_collection_flow.md`](file:///Users/sankarm/Projects/oneCMS/CMS/docs/cms_cash_collection_flow.md), the **2026-11-07** architecture & refund review, the **2026-11-24** client rules & drawer handover design, and the **2026-11-25 Locked-In Design Sign-Off**.

---

## 0. Locked-In Design Decisions (2026-11-25 Sign-Off)

| # | Design Area | Final Locked-In Decision |
| :--- | :--- | :--- |
| **1** | **Collector Unblock Timing** | Unblock **ONLY after Accounts Team acknowledges receipt (`SETTLED`)**; use the 24-hour `collegeadmin` Override for rare morning transit delays. |
| **2** | **Transit Runner Handover** | **Hybrid**: Collector records Runner Name, Role (`CLERK` / `DRIVER` / `SECURITY`), Mobile #, and Pouch Seal #, and prints a 2-part signed Handover Slip (plus optional OTP if the Runner has a OneCMS login). |
| **3** | **College Admin Emergency Override Guardrails** | **24-hour expiry** + **No back-to-back override** (must settle pending batch before another override can be granted) + **Configurable exposure cap in System Settings (default ₹50,000)**. |
| **4** | **Student Cheque Receipt Timing** | Generate official Receipt `RCP-YYYY-NNNNN` immediately on `StudentFeeDetailComponent` (marked **`Pending Clearance / Subject to Realization`**), and auto-reverse the student's `FeeInstallment` rows if Accounts marks the cheque **`BOUNCED`**. |
| **5** | **Accounts Cash Discrepancy Handling** | **Reject the entire batch** with discrepancy remarks so the cashier must resolve/recount and resubmit (cashier remains blocked until exact amount is settled). |
| **6** | **Refund Payout Modes (Client Rule #1)** | Block **`CASH`** refund payout for **ALL refunds** (both system `AUTO_EXCESS` and staff `MANUAL` refunds) — every refund must use `UPI`, `BANK_TRANSFER`, `CHEQUE`, `DEMAND_DRAFT`, or `OneBook`. |
| **7** | **Physical Instrument Scope & Enquiry Modes (Client Rule #2)** | Pre-Enrollment (`ENQUIRY`) allows **`CASH` or `UPI` only**. Admitted Students allow all modes; **`CASH`, `CHEQUE`, and `DEMAND_DRAFT`** are tracked in the physical settlement pouch & bank deposit flow. |
| **8** | **Student Cheque Bounce Penalty** | Restore the student's exact unpaid fee balance **only** (no automatic bounce penalty fee; staff can add any bank charge separately if needed). |
| **9** | **Same-Day Refund Request on `UNSETTLED` Cash Receipt** | **Allow raising the `PENDING` refund request** immediately (e.g., 10:45 AM receipt $\rightarrow$ 11:30 AM refund request); the receipt is **still included 100% intact** in the cashier's evening Cash Settlement batch, and **Refund Approval/Payout stays strictly LOCKED** (`Awaiting Cash Settlement`) until Accounts acknowledges the batch (`SETTLED`). |

---

## 1. Finalized Business & Client Rules (Rules #1 to #4)

1. **Rule #1 — No Refund in `CASH` Payment Mode**:
   - No fee refund (particularly system-generated `AUTO_EXCESS` payments, as well as staff-initiated `MANUAL` refunds) can be paid out in `CASH` mode.
   - All refund payouts on **Finance $\rightarrow$ Refunds** (`/refund-approvals`) must use a traceable banking mode: **`UPI`, `BANK_TRANSFER`, `CHEQUE`, `DEMAND_DRAFT`**, or **OneBook**, with a mandatory reference number.
2. **Rule #2 — Pre-Enrollment (`ENQUIRY`) Payments Allow `CASH` or `UPI` Only**:
   - On **Admission Management $\rightarrow$ Collect Payment $\rightarrow$ Collect Balance** (`/fee-collection`), Pre-Enrollment Enquiry payments allow **`CASH`** or **`UPI`** only.
   - Every Enquiry payment is immediately realized at the counter, allowing immediate receipt generation (`RCP-YYYY-NNNNN`) and same-day **Submit Documents $\rightarrow$ Verify Documents $\rightarrow$ Complete Admission** with zero cheque-bounce risk.
3. **Rule #3 — Admitted Student (`STUDENT`) Cheque Lifecycle & Failure Reversal**:
   - Once an enquired candidate completes admission and becomes a **Student**, `CHEQUE` (and `DEMAND_DRAFT`) payment mode is allowed on **Finance $\rightarrow$ Fee Explorer $\rightarrow$ Student Fee Detail** (`/student-fees/:studentId`).
   - Every Student Cheque follows a strict **6-Stage Custody & Clearance Lifecycle**:
     `1. Collected by Cashier (UNSETTLED / PENDING_CLEARANCE)` $\rightarrow$ `2. In-Transit via Runner (IN_TRANSIT)` $\rightarrow$ `3. Handover & Acknowledged by Accounts Team (SETTLED)` $\rightarrow$ `4. Deposited in Bank by Accounts (BANK_DEPOSITED)` $\rightarrow$ `5A. Succeeded (CLEARED)` **OR** `5B. Failed / Bounced (BOUNCED -> Automated Fee Reversal & Due Balance Restoration)`.
4. **Rule #4 — Cashier Mid-Shift Drawer Handover (`CC1` $\rightarrow$ `CC2` / `collegeadmin`) & College Admin Fallback**:
   - **Mid-Shift Drawer Handover**: If a cashier (`CC1`) needs to leave due to work or personal reasons before evening settlement, `CC1` performs a **Drawer Handover** in the system to another active cashier (`CC2`, `CC3`) or to **`collegeadmin`**:
     1. `CC1` initiates the handover with full Cash Denomination Breakdown & Cheque list (`HND-YYYY-NNNNN`).
     2. The receiving cashier (`CC2` or `collegeadmin`) physically counts the cash/cheques and clicks **"Accept Handover"**.
     3. Upon acceptance, **custody (`current_custodian_user_id`) of those `UNSETTLED` receipts transfers from `CC1` to `CC2` / `collegeadmin`** (while preserving `collected_by_user_id = CC1` for receipt audit history). `CC1`'s unsettled balance drops to `₹0` (unblocking `CC1` completely!), and `CC2` / `collegeadmin` settles the combined drawer at EOD.
   - **College Admin End-to-End Capability**: When `CC1`, `CC2`, `CC3` are unavailable, `collegeadmin` can collect payments, accept drawer handovers, create and directly settle batches (`is_admin_direct_settlement = TRUE`), record Phase 2 bank deposits, clear/bounce cheques, and process refunds.

---

## 2. Review of Cashier-to-Cashier / Cashier-to-Admin Drawer Handover (3 Process Deviations & Solutions)

```mermaid
sequenceDiagram
    autonumber
    actor CC1 as Outgoing Cashier (CC1)
    participant SYS as OneCMS System
    actor CC2 as Receiving Cashier (CC2 or College Admin)
    actor ACC as Accounts Team

    Note over CC1,SYS: Morning: CC1 collects ₹25,000 (3 Cash Receipts + 1 Student Cheque)
    CC1->>SYS: Clicks "Handover Drawer to Cashier / Admin"
    CC1->>SYS: Selects Receiver (CC2 or College Admin) & enters Cash Denominations
    SYS->>SYS: Creates Handover HND-2026-00001 (Status: PENDING_ACCEPTANCE)<br/>Temporarily locks CC1's unsettled receipts from modification

    CC1->>CC2: Physically hands over ₹25,000 Cash & Cheque leaf at counter
    CC2->>SYS: Opens Pending Handover HND-2026-00001, verifies note counts & cheque leaf
    CC2->>SYS: Clicks "Accept Drawer Handover"
    SYS->>SYS: 1. Handover Status -> ACCEPTED<br/>2. Updates receipts: current_custodian_user_id = CC2 (preserves collected_by_user_id = CC1)<br/>3. CC1 Unsettled Balance = ₹0 (CC1 is free to leave & UNBLOCKED!)

    Note over CC2,ACC: Afternoon: CC2 collects another ₹15,000 (Total in CC2 custody = ₹40,000)
    CC2->>SYS: Evening EOD: Creates Settlement Batch SET-2026-00001 for ₹40,000<br/>(Includes CC1's ₹25k + CC2's ₹15k)
    CC2->>ACC: Sends Pouch via Runner / Hands over to Accounts
    ACC->>SYS: Acknowledges Batch SET-2026-00001 -> Status: SETTLED
```

| # | Deviation / Edge Case | What Could Go Wrong Without Guardrails | Engineered Fix in OneCMS |
| :--- | :--- | :--- | :--- |
| **Deviation 1** | **Original Collector vs. Current Custodian (`collected_by` vs. `current_custodian`)** | If we overwrote `collected_by_user_id` on `payment_receipts` when `CC1` hands over to `CC2`, the student's receipt and audit log would falsely show `CC2` collected the payment from the student! | **Dual-Attribution Columns on `payment_receipts`**:<br/>1. `collected_by_user_id` / `collected_by`: Immutable—always shows `CC1` (who collected from the student).<br/>2. `current_custodian_user_id` / `current_custodian_name`: Initialized to `CC1`, and updated to `CC2` (or `collegeadmin`) when `CC2` accepts the handover. **All settlement batches and next-day blocking gates run against `current_custodian_user_id`!** |
| **Deviation 2** | **Unaccepted Handover Loophole (`PENDING_ACCEPTANCE` at EOD)** | What if `CC1` clicks "Handover to `CC2`" at 5:00 PM just to fake a handover, without actually giving the cash to `CC2`, hoping to unblock themselves for tomorrow? | **Custody Transfers ONLY on Receiver Acceptance**:<br/>While a handover is `PENDING_ACCEPTANCE`, `current_custodian_user_id` **remains `CC1`**. If `CC2` (or `collegeadmin`) does not click **Accept Handover**, `CC1` still holds custody and remains responsible/blocked the next day. Also, while a handover is `PENDING_ACCEPTANCE`, `CC1` cannot issue new cash receipts until the handover is either Accepted or Cancelled. |
| **Deviation 3** | **Partial Handover Skimming** | What if `CC1` collected ₹25,000 across 4 receipts, and tries to hand over only ₹15,000 (2 receipts) to `CC2` while pocketing ₹10,000? | **All-or-Nothing Drawer Handover**:<br/>Just like evening settlement batches, a Mid-Shift Drawer Handover automatically includes **100% of `UNSETTLED` physical receipts (`CASH`, `CHEQUE`, `DEMAND_DRAFT`)** currently in `CC1`'s custody, and requires `<app-cash-denomination>` verification before submission and upon acceptance. |

---

## 3. Master Process Flow Diagrams

### 3.1 Mid-Shift Drawer Handover & College Admin Fallback Flow

```mermaid
flowchart TD
    subgraph HANDOVER["1. MID-SHIFT DRAWER HANDOVER (CC1 Leaves Early -> Hands Over to CC2 or College Admin)"]
        H1["CC1 has ₹25,000 Unsettled Cash/Cheques & needs to leave"] --> H2["CC1 opens 'Cash Settlements -> Drawer Handover'<br/>Selects Receiver: CC2 / CC3 / College Admin"]
        H2 --> H3["System auto-includes 100% of CC1's Unsettled Receipts<br/>CC1 enters Cash Denomination Breakdown & submits"]
        H3 --> H4["Receiver (CC2 or College Admin) counts physical cash/cheques<br/>Clicks 'Accept Drawer Handover'"]
        H4 --> H5["Custody Transferred (current_custodian_user_id = Receiver)!<br/>- CC1 Unsettled Custody = ₹0 (CC1 Unblocked & Free to Leave)<br/>- Receiver's Drawer now holds CC1's receipts + Receiver's own receipts"]
    end

    subgraph EOD["2. EVENING SETTLEMENT (By Receiver CC2 or College Admin)"]
        H5 --> E1["Evening EOD: Receiver creates Settlement Batch SET-YYYY-NNNNN<br/>(Includes all receipts where current_custodian_user_id = Receiver)"]
        E1 --> E2{"Who is the Receiver?"}
        E2 -- "Regular Cashier (CC2/CC3)" --> E3["Packs Pouch (Seal #) -> Runner Transit -> Accounts Team Acknowledges<br/>(Strict 4-Eyes: CC2 cannot self-acknowledge)"]
        E2 -- "College Admin (When Accounts/CCs Unavailable)" --> E4["Can hand over to Accounts OR click 'Admin Direct Acknowledge'<br/>(is_admin_direct_settlement = TRUE + Audit Log)"]
        E3 --> E5["Status -> SETTLED -> Phase 2 Bank Deposit (BANK_DEPOSITED)"]
        E4 --> E5
    end
```

### 3.2 Master State & Process Flow Diagram (Student Cheque: Collect $\rightarrow$ Transit $\rightarrow$ Accounts $\rightarrow$ Bank $\rightarrow$ Cleared / Failed)

```mermaid
flowchart TD
    subgraph STAGE1["STAGE 1: Student Cheque Collection (Cashier CC1/CC2/CC3 or College Admin)"]
        S1["Student visits counter to pay Semester Fee by CHEQUE<br/>(Finance -> Fee Explorer -> Student Fee Detail)"] --> S2["Collector enters Mandatory Cheque Metadata:<br/>- Amount & Payment Date<br/>- 6-Digit Cheque No. (transactionReference)<br/>- Issuing Bank Name & Branch<br/>- Cheque Instrument Date<br/>- Drawer / Account Holder Name"]
        S2 --> S3["System generates Receipt RCP-YYYY-NNNNN & allocates FeeInstallment<br/>- settlement_status = 'UNSETTLED'<br/>- instrument_status = 'PENDING_CLEARANCE'<br/>- Refund is LOCKED while PENDING_CLEARANCE"]
    end

    subgraph STAGE2["STAGE 2: Evening Batch & Transit Runner (Front Office -> 8 km -> Accounts)"]
        S3 --> T1["Evening EOD: Current Custodian creates Settlement Batch SET-YYYY-NNNNN<br/>(Auto-loads all UNSETTLED Cash + Student Cheques/DDs in their custody)"]
        T1 --> T2["Packs Cash & Cheque leaf in Security Pouch (Seal #)<br/>Hands to Runner (Clerk / Driver / Security)"]
        T2 --> T3["Batch Status -> IN_TRANSIT<br/>Cheque clearance_status -> IN_TRANSIT"]
    end

    subgraph STAGE3["STAGE 3: Accounts Team Handover & Acknowledgment (Phase 1 Complete)"]
        T3 --> A1["Runner delivers sealed pouch to Accounts Team (or College Admin)"]
        A1 --> A2["Verifies Seal #, recounts Cash notes,<br/>and physically inspects Cheque leaf (Cheque #, Bank, Drawer, Amount)"]
        A2 --> A3["Clicks 'Acknowledge & Settle'<br/>- Batch Status -> SETTLED<br/>- Cheque clearance_status -> ACKNOWLEDGED<br/>- Custodian Immediately Unblocked for Next-Day Collection!"]
    end

    subgraph STAGE4["STAGE 4: Bank Deposit (Phase 2)"]
        A3 --> B1["Accounts / College Admin deposits Cash & Cheques at Bank<br/>Records Deposit DEP-YYYY-NNNNN (Bank A/C, Challan #, UTR #, Date)"]
        B1 --> B2["Batch Status -> BANK_DEPOSITED (Visible on Collector Dashboard)<br/>Cheque clearance_status -> BANK_DEPOSITED (Awaiting Bank Clearing)"]
    end

    subgraph STAGE5["STAGE 5: Bank Clearing Outcome After 2–3 Working Days"]
        B2 --> C1{"Did Cheque Succeed or Fail at Bank?"}
        
        C1 -- "SUCCEEDED (Funds Credited)" --> C2["Accounts / College Admin searches Cheque No. in 'Cheque Clearance Queue'<br/>Clicks 'Mark Cleared' (Enters Bank Value Date)"]
        C2 --> C3["- Receipt instrument_status -> CLEARED<br/>- Cheque clearance_status -> CLEARED<br/>- Student Fee Paid Status Permanently Confirmed!"]

        C1 -- "FAILED / BOUNCED (Dishonoured)" --> F1["Accounts / College Admin searches 6-digit Cheque No. / Drawer Name / Bank<br/>System instantly identifies Student, Roll No., Receipt & Batch"]
        F1 --> F2["Clicks 'Mark Cheque Bounced / Failed'<br/>Enters: Bounce Date, Reason (e.g. Insufficient Funds), Bank Return Memo #"]
        F2 --> F3["AUTOMATED FAILURE REVERSAL ENGINE:<br/>1. Receipt instrument_status -> BOUNCED & Cheque -> BOUNCED<br/>2. Soft-flags Student's FeeInstallment rows (refundedAt = now, refundNumber = 'BOUNCED-RCP-...')<br/>3. Auto-cancels any pending AUTO_EXCESS refund on that instrument<br/>4. Student's Fee Outstanding Balance is 100% RESTORED!<br/>5. Student reappears as DUE in Fee Explorer & Collect Payment<br/>6. Collector's historical settlement remains SETTLED/BANK_DEPOSITED"]
    end
```

---

## 4. Project Implementation Roadmap (5 Milestones)

| Milestone | Scope | Key Deliverables |
| :--- | :--- | :--- |
| **Milestone 1** | **Database Schema & RBAC (`V573`)** | `cash_drawer_handovers` (`HND-YYYY-NNNNN`), `cash_settlement_batches` (`is_admin_direct_settlement`), `cash_settlement_denominations`, `cash_settlement_instruments`, `cash_bank_deposits`, `settlement_admin_overrides`; `collected_by_user_id` & `current_custodian_user_id` on `payment_receipts`; 5 `CASH_SETTLEMENT_*` permissions + full financial permission grant to `collegeadmin`. |
| **Milestone 2** | **Backend Rules & Settlement Engine** | Client Rule #2 (`EnquiryPaymentService`: `CASH`/`UPI` only); Client Rule #1 (`FeeRefundService`: no `CASH` refund mode + settlement/clearance locks); Client Rule #3 (`PaymentCollectionService` cheque metadata + `PaymentReceiptSpecification` cheque search + Cheque Cleared/Bounced reversal engine); Client Rule #4 (Two-party Drawer Handover `CC1` $\rightarrow$ `CC2`/`collegeadmin` + `collegeadmin` direct collection & settlement). |
| **Milestone 3** | **Frontend Collection & Refund Updates** | `ENQUIRY_PAYMENT_MODES` (`CASH`, `UPI`) on `FeeCollectionComponent`; `REFUND_PAYOUT_MODES` (no `CASH`) on `FeeRefundListComponent`; Student Cheque/DD metadata form (`Bank`, `Branch`, `Date`, `Drawer Name`, `6-digit Cheque No.`) on `StudentFeeDetailComponent`; `countsChange` output on `CashDenominationComponent`. |
| **Milestone 4** | **Frontend Cash Settlements & Cheque Clearance Hub** | `/cash-settlements` screen under **Finance** nav with: (1) My Unsettled Drawer, Mid-Shift Drawer Handover (`CC1` $\rightarrow$ `CC2`/`collegeadmin`) & EOD Batch Creation, (2) My Settlement History & Bank Deposit Proof, (3) Accounts Verification Queue (with Admin Direct Acknowledge support), (4) Phase 2 Bank Deposits & Cheque Clearance/Bounce Queue, (5) `COLLEGE_ADMIN` 24h Emergency Overrides. |
| **Milestone 5** | **Testing & Verification** | Unit & integration tests (`./gradlew test`) + Angular production build verification (`npm run build`). |
