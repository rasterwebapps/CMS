# Cash & Cheque Collection Settlement — QA Manual Test Case Report & Codebase Deviation Audit

> **Document Purpose**: Shareable manual QA test plan & execution tracker for the **Cash & Cheque Collection Settlement** module deployed on the testing server (`172.17.1.243`), cross-verified against [CASH_COLLECTION_SETTLEMENT_IMPLEMENTATION_PLAN.md](CASH_COLLECTION_SETTLEMENT_IMPLEMENTATION_PLAN.md).
>
> **Prepared Date**: 2026-11-26  
> **Target Environment**: `https://dev.raster.in:212` (LAN fallback: `https://172.17.1.243:8443`)  
> **Database Migration Level**: `V576__create_cash_collection_settlement.sql` (Applied & Verified)

---

## 1. Test Environment, Roles & Prerequisites

### 1.1 Active Accounts on `172.17.1.243`
| Persona in Plan | Username | Role on Server | Key Permissions for Testing |
| :--- | :--- | :--- | :--- |
| **College Admin (Fallback)** | `collegeadmin` | `collegeadmin` | All 5 `CASH_SETTLEMENT_*` + full Fee Collection, Refund & Override permissions |
| **System / Dev Admin** | `devadmin` | `DEV_ADMIN` | All permissions including `SETTINGS_MANAGE` (System Configurations & Audit Log) |
| **Cashier 1 (`CC1`)** | `frontoffice` | `1-FRONT_OFFICE` | `FEE_COLLECT`, `CASH_SETTLEMENT_VIEW`, `CASH_SETTLEMENT_CREATE` (cannot self-acknowledge) |
| **Accounts Officer 1** | `SKSCONACCOUNTS` | `SKSCON_ACCOUNTS` | `CASH_SETTLEMENT_VIEW`, `CASH_SETTLEMENT_ACKNOWLEDGE`, `CASH_SETTLEMENT_BANK_DEPOSIT`, `FEE_REFUND_APPROVE` |
| **Accounts Officer 2 / Cashier 2** | `boopathi.m` / `jagadesh.r` | `SKSCON_ACCOUNTS_SKSH` | Accounts / Second Cashier role for 4-eyes & handover testing |
| **Non-Finance User (Negative Test)** | `librarian` | `LIBRARIAN` | No `CASH_SETTLEMENT_*` permissions (used to verify RBAC & handover receiver filtering) |

### 1.2 Pre-Test Setup Notes
- **Test Student**: Pick any admitted student on **Finance $\rightarrow$ Fee Explorer** (`/student-fees`) with a finalized fee allocation and at least `₹5,000` pending due balance.
- **Test Enquiry**: Pick any pre-enrollment enquiry on **Admission Management $\rightarrow$ Collect Payment** (`/fee-collection`) with a pending balance.
- **Simulating Next-Day Blocking (Module H)**: To test prior-day unsettled blocking without waiting until tomorrow, backdate one `UNSETTLED` physical receipt's `payment_date` by 1 day on `172.17.1.243`:
  ```sql
  UPDATE payment_receipts
     SET payment_date = CURRENT_DATE - INTERVAL '1 day'
   WHERE receipt_number = '<RCP-2026-XXXXX>';
  ```

---

## 2. Detailed Manual Test Cases (36 Test Cases)

### Module A — RBAC, Navigation & Module Visibility

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-01** | M1 / M4 | Finance navigation & route access | `frontoffice` (`CC1`) | 1. Log in as `frontoffice`.<br>2. Open **Finance** sidebar.<br>3. Click **Cash Settlements** (`/cash-settlements`). | **Cash Settlements** menu item is visible. Page loads **Tab 1 (My Unsettled Drawer)** and **Tab 2 (My Settlements & Bank Proof)**. Accounts Queue, Bank Deposits, and Admin Overrides tabs are hidden. | [ ] |
| **TC-02** | M1 / M4 | Accounts & Admin tab visibility | `SKSCONACCOUNTS` & `collegeadmin` | 1. Log in as `SKSCONACCOUNTS` $\rightarrow$ open `/cash-settlements`.<br>2. Repeat as `collegeadmin`. | `SKSCONACCOUNTS` sees Tabs 1–4 (and Tab 5 read-only without Grant Override button). `collegeadmin` sees all 5 tabs including **Grant 24h Override** action. | [ ] |
| **TC-03** | M1 | Unauthorized user blocked from `/cash-settlements` | `librarian` | 1. Log in as `librarian`.<br>2. Check Finance sidebar & navigate directly to `/cash-settlements`. | Menu item is hidden; direct URL navigation is blocked/redirected by permission guard. | [ ] |

---

### Module B — Client Rule #2: Pre-Enrollment Enquiry Payment Modes (`/fee-collection`)

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-04** | Rule #2 / Dec #7 | Enquiry UI restricts payment modes to `CASH` & `UPI` only | `frontoffice` | 1. Open **Admission Management $\rightarrow$ Collect Payment** (`/fee-collection`).<br>2. Select an enquiry with pending fee.<br>3. Open **Payment Mode** dropdown. | Dropdown lists **ONLY `CASH` and `UPI`**. `CHEQUE`, `DEMAND_DRAFT`, `BANK_TRANSFER`, `CARD`, etc. are NOT shown. | [ ] |
| **TC-05** | Rule #2 | Enquiry `CASH` payment enters unsettled drawer; `UPI` does not | `frontoffice` | 1. Collect `₹500` via `CASH` (enter denominations) on an enquiry.<br>2. Collect `₹500` via `UPI` (with UTR) on an enquiry.<br>3. Open `/cash-settlements` Tab 1. | Receipt `RCP-YYYY-NNNNN` generated immediately for both. **Only the `CASH` receipt** appears in *My Unsettled Drawer* (`settlement_status = UNSETTLED`). `UPI` receipt has `NOT_APPLICABLE` and is excluded from physical settlement. *(Optional API check: `POST` with `CHEQUE` returns error `"restricted to CASH or UPI"`.)* | [ ] |

---

### Module C — Client Rule #3 & Decision #4: Admitted Student Cheque / DD & Cash Collection (`/student-fees/:id`)

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-06** | Rule #3 | Conditional Cheque/DD metadata form fields | `frontoffice` | 1. Open **Finance $\rightarrow$ Fee Explorer $\rightarrow$ Student Fee Detail**.<br>2. Select **CHEQUE** in Payment Mode.<br>3. Switch to **CASH** and back to **DEMAND_DRAFT**. | For `CHEQUE` and `DEMAND_DRAFT`, fields **Issuing Bank Name***, **Branch / IFSC**, **Instrument Date***, and **Drawer / Account Holder Name*** appear. Hidden for `CASH`/`UPI`. | [ ] |
| **TC-07** | Rule #3 / Dec #4 | 6-digit Cheque number & mandatory metadata validation (FE + BE) | `frontoffice` | 1. Select `CHEQUE`, enter 4-digit Cheque No. `1234`, click Submit.<br>2. Enter 6-digit `482910`, leave Bank Name or Drawer Name blank, click Submit. | Error toast blocks submission: `"Cheque number must be a valid 6-digit number."` and `"Please enter Issuing Bank Name, Instrument Date, and Drawer Name..."`. Backend also rejects invalid/missing metadata on direct API calls. | [ ] |
| **TC-08** | Dec #4 | Immediate Student Cheque receipt with `Pending Clearance` stamp | `frontoffice` | 1. Collect `₹1,000` by `CHEQUE` (`482910`, Bank `HDFC Bank`, Branch `Salem`, today's date, Drawer `Test Parent`).<br>2. Inspect the Receipt Dialog.<br>3. Click **Print** / **Download** PDF. | Official receipt `RCP-YYYY-NNNNN` is generated immediately. Dialog shows amber badge **`Pending Clearance / Subject to Realization`**. Printed/downloaded PDF displays **`PENDING CLEARANCE — SUBJECT TO REALIZATION`** stamp and Bank Name alongside Ref No. | [ ] |
| **TC-09** | Dec #7 | Student `DEMAND_DRAFT` collection tracked in physical drawer | `frontoffice` | 1. Collect `₹1,000` by `DEMAND_DRAFT` (`DD-998811`, Bank `SBI`, today's date, Drawer `Parent`).<br>2. Open `/cash-settlements` Tab 1. | Receipt generated with `Pending Clearance / Subject to Realization` stamp. Appears in *My Unsettled Drawer* under **Cheques & DDs in Drawer**. | [ ] |
| **TC-10** | Dec #7 | Student `CASH` collection requires denomination match | `frontoffice` | 1. Select `CASH` for `₹1,500`.<br>2. Enter `2 × ₹500` (`₹1,000` mismatch).<br>3. Fix to `3 × ₹500` (`₹1,500`) and submit. | Confirm button stays disabled while denomination total ≠ `₹1,500`. Succeeds on exact match; receipt appears in *My Unsettled Drawer* under **Physical Cash in Drawer**. | [ ] |

---

### Module D — Receipts List Search, Status Badges & Printable Receipts (`/receipts`)

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-11** | M2 / M3 | Search receipts by Cheque No., Issuing Bank & Drawer Name | `SKSCONACCOUNTS` | 1. Open **Finance $\rightarrow$ Receipts** (`/receipts`).<br>2. Search `482910` (Cheque No.).<br>3. Search `HDFC Bank`.<br>4. Search `Test Parent`. | Search placeholder mentions cheque/UTR, bank, drawer. All 3 searches return the matching Student Cheque receipt. | [ ] |
| **TC-12** | M3 | Status badges on `/receipts` | `SKSCONACCOUNTS` | Inspect the Status column for Cash (`UNSETTLED`), Cheque (`PENDING_CLEARANCE`), and `UPI` receipts. | Cash receipt shows amber `UNSETTLED` badge; Cheque receipt shows amber `Pending Clearance` + `UNSETTLED` badges; `UPI` receipt shows no settlement badge. | [ ] |
| **TC-13** | Dec #4 | Re-print / download Cheque receipt from `/receipts` | `SKSCONACCOUNTS` | Click Print / Download on the `PENDING_CLEARANCE` Cheque receipt row. | PDF includes **`PENDING CLEARANCE — SUBJECT TO REALIZATION`** stamp and issuing bank name. (After TC-33 bounce, re-printing shows red **`CHEQUE BOUNCED — PAYMENT REVERSED`** stamp.) | [ ] |

---

### Module E — Rule #4 & Deviations 1–3: Mid-Shift Drawer Handover (`CC1` $\rightarrow$ `CC2` / `collegeadmin`)

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-14** | Rule #4 | Eligible Receiver dropdown filters out non-cashier/non-admin users | `frontoffice` (`CC1`) | 1. On `/cash-settlements` Tab 1 (with unsettled receipts), click **Mid-Shift Handover to Cashier / College Admin**.<br>2. Inspect **Handover To** dropdown. | Only active users holding `CASH_SETTLEMENT_CREATE` or `CASH_SETTLEMENT_OVERRIDE` appear (e.g., `collegeadmin`, other cashiers). `librarian` and `CC1` themselves do **not** appear. | [ ] |
| **TC-15** | Dev #2 & #3 | Initiate all-or-nothing handover; `CC1` paused while `PENDING_ACCEPTANCE` | `frontoffice` (`CC1`) | 1. Select receiver `collegeadmin`, enter reason `"Leaving early for official work"`, enter exact cash denominations, submit.<br>2. Try collecting a new payment as `frontoffice` on `/fee-collection` or `/student-fees`. | Handover `HND-YYYY-NNNNN` created (`PENDING_ACCEPTANCE`) containing **100%** of `CC1`'s unsettled Cash + Cheques/DDs (no partial selection allowed). Outgoing Pending Handover card appears. Attempting new collection is **blocked** (`"Collection is paused while your Mid-Shift Drawer Handover is awaiting receiver acceptance"`). | [ ] |
| **TC-16** | Dev #2 | Cancel outgoing handover restores `CC1`'s drawer | `frontoffice` (`CC1`) | 1. On the Outgoing Pending Handover card, click **Cancel Handover**.<br>2. Check Tab 1 KPIs and eligibility banner. | Status becomes `CANCELLED`. All receipts return to `UNSETTLED` in `CC1`'s custody. `CC1` is eligible to collect again. | [ ] |
| **TC-17** | Dev #2 | Receiver rejects handover restores `CC1`'s drawer | `frontoffice` $\rightarrow$ `collegeadmin` | 1. `CC1` re-initiates handover to `collegeadmin`.<br>2. Log in as `collegeadmin` $\rightarrow$ `/cash-settlements` Tab 1 $\rightarrow$ click **Reject** on Incoming Handover. | Handover marked `REJECTED`. Custody stays with `CC1` (`current_custodian_user_id = CC1`); receipts reappear in `CC1`'s unsettled drawer. | [ ] |
| **TC-18** | Dev #1 & #2 | Receiver accepts handover transfers custody while preserving Original Collector | `frontoffice` $\rightarrow$ `collegeadmin` | 1. `CC1` initiates handover `HND-YYYY-NNNNN` to `collegeadmin`.<br>2. Log in as `collegeadmin` $\rightarrow$ Tab 1 $\rightarrow$ click **Accept Drawer**.<br>3. Check both `CC1`'s and `collegeadmin`'s Tab 1 drawers. | `CC1`'s unsettled balance drops to **`₹0`** (`CC1` is completely unblocked!). All handed-over receipts now appear in `collegeadmin`'s *Unsettled Physical Receipts* table with **Original Collector = `Front Office`** preserved intact! | [ ] |

---

### Module F — Phase 1: EOD Batch Creation, Two-Step Runner Transit & Accounts Verification

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-19** | Dec #2 / #3 | EOD Batch auto-includes 100% of unsettled drawer & enforces Seal # + Denominations | `frontoffice` | 1. Ensure `frontoffice` has unsettled Cash + Cheque receipts.<br>2. Click **Initiate EOD Settlement Batch**, select **Via Transit Runner**, leave Seal # blank $\rightarrow$ try submit.<br>3. Enter Seal # `SEAL-9001`, leave Runner Name blank, enter exact Cash Denominations, submit. | Blank Seal # is rejected for `COURIER_RUNNER`. With Seal # + exact denominations, batch `SET-YYYY-NNNNN` is created in **`PENDING_HANDOVER`** status with a 6-digit Pickup OTP. All unsettled receipts move out of Tab 1. | [ ] |
| **TC-20** | Dec #2 | Two-Step Transit Runner Pickup (Batch Detail Drawer) | `frontoffice` | 1. Open `SET-YYYY-NNNNN` from Tab 2 (*My Settlements & Bank Proof* $\rightarrow$ **View Receipts**).<br>2. In **Handover to Transit Runner (Record Pickup)** panel, enter Runner Name `Ravi Kumar`, Role `DRIVER`, Mobile `9876543210`, Seal `SEAL-9001`, wrong OTP `000000` $\rightarrow$ verify error.<br>3. Enter correct OTP (or leave OTP blank) and click **Confirm Runner Pickup**. | Wrong OTP is rejected (`"Invalid handover OTP"`). Valid submission transitions batch and all included Cheques/DDs to **`IN_TRANSIT`**. Clicking **Print Handover Slip** triggers print dialog. | [ ] |
| **TC-21** | Dec #2 | One-Step Runner Dispatch at Batch Creation | `frontoffice` | Create another batch selecting **Via Transit Runner** and filling Seal # + Runner Name/Role/Mobile upfront. | Batch is immediately created in **`IN_TRANSIT`** status without needing a second pickup step. | [ ] |
| **TC-22** | Rule #4 | 4-Eyes Enforcement: Regular cashier cannot self-acknowledge | `frontoffice` | Attempt via API (`POST /finance/cash-settlements/batches/{id}/acknowledge`) as `frontoffice` on their own batch. | Rejected with **HTTP 403 Forbidden** (`"Self-acknowledgment is not permitted"`). | [ ] |
| **TC-23** | Dec #5 | Accounts Rejects Batch on Discrepancy | `SKSCONACCOUNTS` | 1. Log in as `SKSCONACCOUNTS` $\rightarrow$ Tab 3 (*Accounts Verification Queue*).<br>2. Click **Inspect / Verify** on `SET-YYYY-NNNNN`.<br>3. Enter Rejection Reason `"Shortage of ₹500 found in pouch recount"` and click **Reject Entire Batch**. | Batch status becomes **`REJECTED`**. All receipts revert to **`UNSETTLED`** in `frontoffice`'s Tab 1 drawer (and if prior-day, `frontoffice` stays blocked until exact amount is resubmitted & settled). | [ ] |
| **TC-24** | Dec #1 | Accounts Acknowledges Batch (`SETTLED`) & Unblocks Collector | `SKSCONACCOUNTS` | 1. `frontoffice` resubmits batch.<br>2. `SKSCONACCOUNTS` opens Tab 3 $\rightarrow$ **Inspect / Verify** $\rightarrow$ enters remarks `"Seal intact, cash & cheques verified"` $\rightarrow$ clicks **Acknowledge & Mark SETTLED**. | Batch status becomes **`SETTLED`**, linked receipts become **`SETTLED`**, cheques become **`ACKNOWLEDGED`**. Any active override for `frontoffice` is marked `CONSUMED_BY_SETTLEMENT`. Collector is immediately unblocked. | [ ] |

---

### Module G — Rule #4: College Admin Direct Settlement Fallback

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-25** | Rule #4 | `collegeadmin` collects, creates batch & self-acknowledges | `collegeadmin` | 1. Log in as `collegeadmin`, collect a `CASH` receipt (`₹500`).<br>2. Tab 1 $\rightarrow$ create EOD batch (`DIRECT_ACCOUNTS`).<br>3. Tab 3 $\rightarrow$ inspect own batch $\rightarrow$ click **Acknowledge & Mark SETTLED**. | Succeeds cleanly (no 403). Batch transitions to **`SETTLED`** with `is_admin_direct_settlement = TRUE` in DB and `CASH_SETTLEMENT_ADMIN_DIRECT_ACKNOWLEDGED` recorded in `audit_logs`. | [ ] |

---

### Module H — Decision #3: Next-Day Block, 24h Emergency Override & System Settings Audit Trail

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-26** | Dec #1 | Prior-day unsettled receipt blocks next-day collection | `frontoffice` | 1. Backdate one `UNSETTLED` receipt of `frontoffice` to yesterday (see §1.2 SQL).<br>2. Open `/cash-settlements` Tab 1.<br>3. Try collecting a new payment on `/fee-collection` or `/student-fees`. | Tab 1 shows red **`Collection Blocked — Settlement Required`** banner with count, amount, and oldest date. Attempting to collect a new payment fails with `"Collection blocked: You have ... unsettled physical receipt(s)..."`. | [ ] |
| **TC-27** | Dec #3 | Admin Overrides tab shows live read-only Exposure Cap | `collegeadmin` | 1. Log in as `collegeadmin` $\rightarrow$ Tab 5 (*Admin Overrides*).<br>2. Check the banner at the top & the Grant Override subpanel. | Displays **`Active Emergency Override Exposure Cap: ₹50,000`** read-only, noting changes are managed in **Settings $\rightarrow$ System Configurations** (no inline edit box on Tab 5). | [ ] |
| **TC-28** | Dec #3 | Grant 24h Override guardrails (min 25-char remarks, exposure cap, no back-to-back) | `collegeadmin` | 1. On Tab 5, click **Grant 24h Override** for blocked `frontoffice`.<br>2. Try remarks `< 25 chars` $\rightarrow$ verify error.<br>3. *(If prior-day unsettled > ₹50,000)* Verify cap rejection.<br>4. With unsettled `<= ₹50,000` and ≥25-char remarks, confirm override.<br>5. Verify `frontoffice` is now unblocked.<br>6. Attempt to grant a second override before `frontoffice` settles $\rightarrow$ verify rejection. | Remarks `< 25` chars rejected; exposure `> ₹50,000` rejected; valid override unlocks `frontoffice` until `23:59:59` today (new receipts link `issued_under_override_id`); active/back-to-back override strictly rejected until pending batch is `SETTLED`. | [ ] |
| **TC-29** | Client Rule (2026-11-26) | Increasing Exposure Cap in System Settings + Audit Log | `devadmin` | 1. Open **Settings $\rightarrow$ System Configurations** (`/settings`).<br>2. Search `finance.settlement_override_max_amount`.<br>3. Try saving `0` or `-500` or `abc` $\rightarrow$ verify validation error.<br>4. Update value from `50000` to `150000` and save.<br>5. Check `/cash-settlements` Tab 5 & Audit Logs (`audit_logs` table).<br>6. Revert value back to `50000`. | Invalid/non-positive values rejected. Valid update (`150000`) immediately reflects as **`₹1,50,000`** on Tab 5 (no upper ceiling). `audit_logs` records `SYSTEM_CONFIG_UPDATED` with actor `devadmin` and `"Updated config finance.settlement_override_max_amount: 50000 -> 150000"`. | [ ] |
| **TC-30** | Dec #1 | `IN_SETTLEMENT` (unacknowledged) prior-day batch keeps collector blocked | `frontoffice` | Have `frontoffice` create an EOD batch for yesterday's receipts (`PENDING_HANDOVER` / `IN_TRANSIT`) **without** Accounts acknowledging it yet, then try collecting a new payment. | Still **blocked**! Unblocking happens **ONLY** after Accounts marks the batch `SETTLED` (Decision #1). | [ ] |

---

### Module I — Phase 2: Bank Deposit Recording & Student Cheque Clearance / Automated Bounce Reversal

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-31** | M4 / Phase 2 | Record Phase 2 Bank Deposit & verify Collector visibility | `SKSCONACCOUNTS` + `frontoffice` | 1. `SKSCONACCOUNTS` opens Tab 4 (*Bank Deposits & Cheque Clearance*).<br>2. Select one or more `SETTLED` batches, enter Bank `HDFC Bank`, A/C `5010004912`, Deposit Date, Mode `BRANCH_COUNTER`, Challan `CH-2026-01`, UTR `UTR2026001`, click **Record Bank Deposit**.<br>3. Log in as `frontoffice` $\rightarrow$ Tab 2 (*My Settlements & Bank Proof*). | Deposit `DEP-YYYY-NNNNN` created; batch & receipts move to **`BANK_DEPOSITED`**; included cheques move to **`BANK_DEPOSITED`**. Collector sees Bank Name, Challan #, UTR #, and Deposit Date on Tab 2. | [ ] |
| **TC-32** | Rule #3 (Stage 5A) | Mark Student Cheque / DD **CLEARED** | `SKSCONACCOUNTS` | 1. On Tab 4 Cheque Queue, search by 6-digit Cheque/DD No. (e.g. `DD-998811`).<br>2. Click **Mark Cleared**, enter Bank Value Date, click **Confirm Cleared**. | Instrument & Receipt `instrument_status` become **`CLEARED`**. Student fee paid status is permanently confirmed; `/receipts` removes `Pending Clearance` badge. | [ ] |
| **TC-33** | Rule #3 (Stage 5B) / Dec #4 & #8 | Mark Student Cheque **BOUNCED** $\rightarrow$ Automated Fee Reversal | `SKSCONACCOUNTS` | 1. Note student's current Paid & Pending balance on `/student-fees/:id`.<br>2. On Tab 4 Cheque Queue, search `482910`, click **Mark Bounced**.<br>3. Select `INSUFFICIENT_FUNDS`, Return Memo `MEMO-482910`, Remarks `"Dishonoured by bank"`, click **Confirm Bounce & Reverse Fee**.<br>4. Re-check `/student-fees/:id`, `/receipts`, and `/cash-settlements` Tab 2. | 1. Instrument & Receipt marked **`BOUNCED`**.<br>2. Student's `FeeInstallment` rows soft-reversed (`refund_number = 'BOUNCED-RCP-...'`).<br>3. Student's exact unpaid due balance is **100% restored** with **zero automatic penalty fee** (Decision #8).<br>4. Any pending `AUTO_EXCESS` refund on that receipt is auto-rejected.<br>5. Collector's historical batch remains `BANK_DEPOSITED` (not broken). | [ ] |

---

### Module J — Client Rule #1 & Decisions #6, #9: Refund Payout Guardrails (`/refund-approvals`)

| TC ID | Plan Ref | Test Scenario | Role | Steps | Expected Result | Status |
| :--- | :--- | :--- | :--- | :--- | :--- | :---: |
| **TC-34** | Dec #9 | Same-day Refund Request on `UNSETTLED` Cash Receipt is allowed, but Approval is **LOCKED** | `frontoffice` + `SKSCONACCOUNTS` | 1. Collect a `CASH` receipt (`₹500`, stays `UNSETTLED`).<br>2. On `/receipts`, click **Request Refund** on that receipt.<br>3. Open **Finance $\rightarrow$ Refunds** (`/refund-approvals`) and select the `PENDING` refund.<br>4. Settle the cashier's batch (`SETTLED`) and reload `/refund-approvals`. | 1. Raising the `PENDING` refund request **succeeds**.<br>2. On `/refund-approvals`, amber lock banner **`Approval Locked — Settlement / Clearance Pending`** (`Awaiting Cash Settlement`) is shown, and **both Manual Approve and Approve via OneBook buttons are disabled** (backend also rejects API calls).<br>3. Receipt is still included 100% intact in EOD settlement.<br>4. Once batch is `SETTLED`, lock clears and approval unlocks! | [ ] |
| **TC-35** | Rule #1 / Dec #6 | Block `CASH` refund payout for ALL refunds & require Transaction Reference | `SKSCONACCOUNTS` | 1. On `/refund-approvals`, click **Approve** on an eligible `PENDING` refund (both `MANUAL` and `AUTO_EXCESS`).<br>2. Inspect **Payment Mode** dropdown.<br>3. Select `BANK_TRANSFER`, leave Transaction Reference blank $\rightarrow$ try Confirm.<br>4. Enter UTR `UTR-RFND-01` and Confirm. | **`CASH` is completely absent** from Payment Mode dropdown (only `UPI`, `BANK_TRANSFER`, `CHEQUE`, `DEMAND_DRAFT`). Blank reference is rejected. Backend also rejects `"paymentMode": "CASH"` via direct API. Valid banking mode + UTR approves cleanly. | [ ] |
| **TC-36** | Rule #3 / Dec #9 | Refund blocked on `PENDING_CLEARANCE` & `BOUNCED` Cheque receipts | `SKSCONACCOUNTS` | 1. Try raising a refund on a `BOUNCED` Cheque receipt (`482910`).<br>2. Raise a refund on a `PENDING_CLEARANCE` Cheque receipt and inspect `/refund-approvals`. | 1. Initiating a refund on a `BOUNCED` receipt is **blocked immediately** (`"Cannot initiate a refund for a bounced Cheque/DD receipt"`).<br>2. Refund on a `PENDING_CLEARANCE` cheque is locked on `/refund-approvals` (`Awaiting Bank Clearance`) until marked `CLEARED`. | [ ] |

---

## 3. Known Deviations & Current Codebase Caveats (Audit Findings)

QA should be aware of the following **6 verified UI/workflow simplifications** between the master specification and the current deployed build on `172.17.1.243`. None of these break financial integrity or backend guardrails, but QA should **not** file them as unexpected regressions unless Product decides to prioritize them as Phase 2 UI enhancements:

| # | Area | Master Plan Specification | Current Deployed Codebase Behavior | Impact | QA Guidance |
| :--- | :--- | :--- | :--- | :---: | :--- |
| **D1** | **Accounts Recount Denominations UI** (Tab 3) | Accounts Officer recounts physical cash notes before acknowledging a batch. | Backend `acknowledgeBatch()` supports and validates `verifiedDenominations` if sent, **but** Tab 3 (*Accounts Verification & Sign-Off*) currently collects Verification Remarks / Rejection Reason only (no `<app-cash-denomination>` grid rendered on Tab 3). | **Medium** | Test batch inspection, receipt verification, Reject, and Acknowledge via remarks on Tab 3. |
| **D2** | **Drawer Handover Acceptance Denomination Grid** (Tab 1, Dev #3) | Receiver verifies `<app-cash-denomination>` upon accepting a Mid-Shift Drawer Handover. | Outgoing cashier (`CC1`) **must** enter exact `<app-cash-denomination>` before submitting. Receiving cashier (`CC2`/`collegeadmin`) sees totals + reason and clicks single-click **Accept Drawer** (sender's `denominationJson` is saved in DB but not yet rendered as a recount grid on acceptance). | **Medium** | Verify `CC1` denomination lock on initiation, custody transfer on Accept, and rollback on Reject/Cancel. |
| **D3** | **2-Part Signed Handover Slip Print** (Decision #2) | Print a dedicated 2-part signed Handover Slip (Collector / Runner / Accounts signature boxes). | Clicking **Print Handover Slip** invokes `window.print()` on the Batch Detail view rather than generating a dedicated formatted 2-part PDF slip. | **Low** | Verify the Batch Detail drawer displays Batch #, Seal #, Pickup OTP, Totals, and Itemized Receipts, and triggers browser print. |
| **D4** | **History Tables on Tabs 4 & 5** (UI) | View historical Phase 2 Bank Deposits and historical Admin Overrides. | Backend APIs (`GET /bank-deposits`, `GET /overrides`) and Angular signals (`bankDeposits()`, `overrides()`) are loaded, **but** Tab 4 does not yet render a past Bank Deposits table (deposit proof *is* shown per batch on Tab 2) and Tab 5 does not yet render a past Overrides history table (active override badge *is* shown on the Unsettled Collectors table). | **Low** | Verify Phase 2 bank deposit proof on Tab 2 (*My Settlements & Bank Proof*) and active overrides on Tab 5 Unsettled Collectors table. |
| **D5** | **Admin Direct Settlement Badge** (Rule #4) | Visually flag `collegeadmin` self-acknowledged batches (`is_admin_direct_settlement = TRUE`). | Persisted accurately in `cash_settlement_batches.is_admin_direct_settlement`, returned in API DTO, and logged as `CASH_SETTLEMENT_ADMIN_DIRECT_ACKNOWLEDGED` in `audit_logs`, **but** no visual `[Admin Direct]` chip is rendered in Tab 2/Tab 3 tables yet. | **Low** | Verify via DB/Audit Log and confirm `collegeadmin` self-acknowledgment succeeds without 403. |
| **D6** | **Re-Printing Cheque Receipt from `StudentFeeDetailComponent`** (Decision #4) | Printed receipt shows `Pending Clearance / Subject to Realization` or `Cheque Bounced`. | Works on **immediate post-collection Receipt Dialog** (`StudentFeeDetailComponent`) **and** on **Finance $\rightarrow$ Receipts** (`/receipts`). However, re-printing from the legacy grouped receipt list *inside* `/student-fees/:id` does not pass `instrumentStatus`. | **Low** | Test receipt print/download stamps immediately after collection and from **Finance $\rightarrow$ Receipts** (`/receipts`). |

---

## 4. QA Execution Sign-Off Summary

| Module | Test Cases | Passed | Failed | Blocked | Tester / Notes |
| :--- | :---: | :---: | :---: | :---: | :--- |
| **A. RBAC & Navigation** | TC-01 – TC-03 (3) | | | | |
| **B. Enquiry Modes (Rule #2)** | TC-04 – TC-05 (2) | | | | |
| **C. Student Cheque/DD & Cash** | TC-06 – TC-10 (5) | | | | |
| **D. Receipts Search & Print Stamps** | TC-11 – TC-13 (3) | | | | |
| **E. Mid-Shift Drawer Handover** | TC-14 – TC-18 (5) | | | | |
| **F. EOD Batch, Runner & Accounts Ack** | TC-19 – TC-24 (6) | | | | |
| **G. College Admin Direct Fallback** | TC-25 (1) | | | | |
| **H. Next-Day Block, Override & Audit** | TC-26 – TC-30 (5) | | | | |
| **I. Bank Deposits & Cheque Bounce** | TC-31 – TC-33 (3) | | | | |
| **J. Refund Guardrails (Rule #1 / Dec #9)** | TC-34 – TC-36 (3) | | | | |
| **TOTAL** | **36 Test Cases** | | | | |
