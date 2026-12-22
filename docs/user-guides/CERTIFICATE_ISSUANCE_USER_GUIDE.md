# Transfer Certificate (TC) & Course Completion Certificate (CCC) — User Guide

**SKS College Of Nursing · OneCMS**
**Version 1.0 | December 2026**

---

## 1. Overview

The **Certificates** module in OneCMS manages the complete lifecycle of official student exit certificates:

- **Transfer Certificate (TC):** Issued to students who have **Graduated**, **Withdrawn**, or been **Expelled** from the college.
- **Course Completion Certificate (CCC):** Issued exclusively to **Graduated** students who have zero unresolved academic arrears.

Every issued certificate PDF is **permanently archived in MinIO** at the moment of issuance. Reprinting always streams the exact original archived PDF—never regenerating it—ensuring tamper-proof audit compliance.

### Where to Access

Navigate via the left sidebar:

> **Student Management → Certificates** (`/certificates`)

### Screen Layout at a Glance

| Area | What It Shows |
|---|---|
| **Header Actions** | **Export Excel**, **Export PDF**, **Print Pack (N)** (when rows are selected), **Issue TC**, and **Issue CCC** |
| **KPI Summary Strip** | 4 live counters: **Active Transfer Certificates**, **Active Course Completion**, **Pending Admin Approvals** (highlighted when > 0), and **Superseded / Cancelled Archive** |
| **Tab 1: Certificates Register** | Searchable, filterable, sortable table of all issued, superseded, and cancelled certificates with Print, Version History, Re-issue, and Cancel actions |
| **Tab 2: Pending Approvals** | 2-step **Maker–Checker** approval queue for Clearance Overrides and Edited Re-issue requests (with live badge count) |
| **Tab 3: Bulk Issue (Cohort)** | Batch issuance of TC or CCC (separately) for cleared graduated students in a cohort, followed by a single Merged Print Pack download |

---

## 2. Roles & Permissions Matrix

Certificate actions are controlled by 8 granular permissions. By default, **College Admin** (`COLLEGE_ADMIN` / `collegeadmin`) holds all 8 permissions. Office/Registrar staff can be granted standard operational permissions while reserving override, approval, and cancellation rights for College Admin.

| Permission Code | Capability | Typical Role |
|---|---|---|
| `CERTIFICATE_VIEW` | Open Certificates screen, view Register, Pending Approvals, Version History, and preview PDFs | All authorized staff |
| `CERTIFICATE_ISSUE` | Issue clean TC/CCC (single & bulk), print first official copy, and submit Maker approval requests | Office Staff / Registrar / Admin |
| `CERTIFICATE_REPRINT` | Reprint an already-printed official certificate (streams archived MinIO copy) | Office Staff / Registrar / Admin |
| `CERTIFICATE_EXPORT` | Export Certificates Register to Excel (`.xlsx`) or PDF (`.pdf`) | Office Staff / Admin |
| `CERTIFICATE_DATE_OVERRIDE` | Edit auto-prefilled **Course Start Date** or **Date of Leaving** (mandatory reason required) | College Admin |
| `CERTIFICATE_CLEARANCE_OVERRIDE` | Issue directly despite pending dues, or Approve/Reject `CLEARANCE_OVERRIDE` requests | College Admin |
| `CERTIFICATE_REISSUE_APPROVE` | Supersede & re-issue directly (v+1), or Approve/Reject `EDITED_REISSUE` requests | College Admin |
| `CERTIFICATE_CANCEL` | Cancel an active `ISSUED` certificate (mandatory reason required; PDF remains archived) | College Admin |

---

## 3. One-Time Setup Prerequisites (Admin)

Before issuing the first TC or CCC, verify these three configurations:

### 3.1 Institution Branding & Print Mode
Go to **Preferences → Settings → Branding**:

| Setting | Purpose | Example |
|---|---|---|
| **College Short Code** | Prefix in every certificate number *(Mandatory)* | `SKSCON` |
| **Affiliating University** | Printed on letterhead and CCC body *(Mandatory)* | `The Tamil Nadu Dr. M.G.R. Medical University, Chennai.` |
| **Govt. Approval / Recognition Details / Website** | Printed in the official letterhead header | `Approved by Govt. Of Tamil Nadu...` |
| **College Logo** | Upload **PNG or JPG** (max 2 MB). *SVG logos are skipped in server-side PDFs.* | College emblem `.png` |
| **Certificate Letterhead Mode** | Choose **Full Letterhead (Blank A4 Paper)** or **Pre-Printed Stationery (Leave Top Blank)** | `FULL_LETTERHEAD` |
| **Pre-Printed Top Margin (mm)** | Shown when Pre-Printed Stationery is selected (20–120 mm, default `45` mm) | `45` |

### 3.2 Course Certificate Metadata
Go to **Preferences → Courses → Edit Course**:

| Field | Required For | Example |
|---|---|---|
| **Certificate Code** | TC & CCC (used in certificate number) | `B.Sc.(N)` |
| **Certificate Short Name** | TC & CCC (exact casing preserved) | `B.Sc. Nursing` |
| **Certificate Full Name** | CCC (formal degree title in certificate body) | `Bachelor of Science in Nursing` |
| **Certificate Duration (Years)** | Optional override (defaults to Program duration) | `4` (or `2` for Post Basic B.Sc.) |

### 3.3 Student Profile Completeness
The system automatically validates the student's profile before enabling issuance:

| Requirement | Transfer Certificate (TC) | Course Completion Certificate (CCC) |
|---|---|---|
| **Allowed Student Status** | `GRADUATED`, `WITHDRAWN`, or `EXPELLED` | `GRADUATED` only |
| **Academic Arrears** | Not blocked | Zero unresolved `FAIL` published exam results |
| **University Register Number** | Required for `GRADUATED` *(falls back to Admission No for `WITHDRAWN`/`EXPELLED`)* | Always required |
| **Admission Number & Gender** | Required | Required |
| **DOB, Father's Name, Mother's Name, Nationality, Religion, Community** | All 6 required | Not required |

---

## 4. Certificate Numbering & Auto-Prefilled Dates

### 4.1 Deterministic Certificate Number Format
Certificate numbers are generated automatically and guaranteed unique across active certificates:

```text
{CollegeShortCode}/{CourseCertificateCode}/{TC|CC}-{LeavingYear}/{RegisterOrAdmissionNo}

Examples:
  TC  →  SKSCON/B.Sc.(N)/TC-2026/660021607002
  CCC →  SKSCON/B.Sc.(N)/CC-2026/660021607002
```

- At most **one active `ISSUED` TC** and **one active `ISSUED` CCC** can exist per student at any time.
- A live **Preview Certificate No** updates automatically in the issuance dialog if you change the Date of Leaving year.

### 4.2 Date Auto-Prefill & Override Rules
To prevent accidental tampering, **Course Start Date** and **Date of Leaving** are auto-prefilled from system records (displayed with a source badge) and locked for users without `CERTIFICATE_DATE_OVERRIDE`:

- **Course Start Date priority:** (1) Term 1 Start Date → (2) Earliest Term Enrollment Start Date → (3) Cohort Academic Year Start Date → (4) Admission Date fallback. *(Student Admission Date is never mutated.)*
- **Date of Leaving priority:** (1) Student `Leaving Date` (shared single source of truth across TC & CCC) → (2) Final completed Term End Date → (3) Graduation Promotion Decision Date → (4) Manual entry if none exists.
- **Sibling Sync Warning:** If an active TC already exists with a different Date of Leaving than the CCC you are issuing (or vice versa), the dialog shows an amber warning so both certificates stay consistent.
- **Date Override:** Users with `CERTIFICATE_DATE_OVERRIDE` may edit auto-prefilled dates, but **must** enter a **Date Override Reason** (recorded in the audit log).

---

## 5. Consolidated Clearance & Eligibility Check

Whenever you select a student in **Issue TC** or **Issue CCC**, OneCMS runs a live consolidated clearance check across all enabled modules:

| # | Category | Department | Blocking? | What Is Checked |
|---|---|---|---|---|
| 1 | **Academic Eligibility** | Academics | **Yes** | Eligible status (TC: Graduated/Withdrawn/Expelled; CCC: Graduated + zero unresolved arrears) |
| 2 | **College Fees** | Accounts | **Yes** | Unpaid semester/tuition/installment fees and outstanding term fee demands |
| 3 | **Penalties / Fines** | Accounts | **Yes** | Unpaid, unwaived late-fee or disciplinary penalties |
| 4 | **Cheque / DD Settlement** | Accounts | **Yes** | Uncleared cheques or demand drafts still pending bank realization |
| 5 | **Library Books** | Library | **Yes** | Any books currently `ISSUED`, `OVERDUE`, or `LOST` |
| 6 | **Library Fines** | Library | **Yes** | Any unpaid library fines |
| 7 | **Hostel Clearance** | Hostel | **Yes** | Active hostel room allocation (room not yet vacated) |
| 8 | **Original Admission Documents** | Admissions Office | **No (Reminder)** | Verified original admission documents not yet marked Returned |

- Disabled modules appear as **Not Applicable** and do not block issuance.
- Click **Re-check Clearance** inside the dialog at any time after a student clears dues at the counter.

---

## 6. Workflow 1: Issuing a Single TC or CCC

```text
  Click "Issue TC" or "Issue CCC"
        │
        ▼
  Filter & Select Eligible Student (active TC/CCC holders auto-excluded)
        │
        ▼
  Review Consolidated Clearance Report & Profile Completeness
        │
        ├── Profile Incomplete?
        │     └──► Update Student / Course / Branding settings first
        │
        ├── All Clearances Passed?
        │     └──► Click "Issue TC/CCC & Archive PDF" ──► ISSUED (PDF archived)
        │
        └── Clearance Pending / Blocked?
              ├── Has CERTIFICATE_CLEARANCE_OVERRIDE (Admin):
              │     Enter Override Reason ──► "Admin Override & Issue PDF" ──► ISSUED
              └── Standard Staff (CERTIFICATE_ISSUE only):
                    Enter Reason ──► "Request College Admin Approval"
                                 ──► Pending Approvals Tab (PENDING)
```

### Step-by-Step Instructions

1. Open **Student Management → Certificates**.
2. Click **Issue TC** (for Transfer Certificate) or **Issue CCC** (for Course Completion Certificate) in the top-right header.
3. **Locate the student:**
   - Filter by **Academic Year**, **Program**, **Course**, **Student Status** *(TC only)*, or type Name / Admission No / University Register No in **Search Student**.
   - By default, the picker shows **Recent (last 6 months)** students without an active certificate of that type. Click the **All** scope toggle to view older batches.
4. Click the student row to load their **Consolidated Clearance & Eligibility Report**.
5. Verify the **Live Certificate No Preview** and auto-prefilled dates:
   - **Course Start Date** & **Date of Leaving** (edit only if permitted, with a mandatory Date Override Reason).
   - **Date of Issue** (defaults to today).
   - **Conduct and Character:** `EXCELLENT`, `VERY GOOD`, `GOOD`, or `SATISFACTORY`.
   - *(TC only)* **Reason for Leaving:** `COURSE COMPLETED`, `DISCONTINUED`, or `OTHER` (custom text).
   - *(TC only)* **Whether Qualified for Promotion:** `REFER THE MARK STATEMENT`, `YES — QUALIFIED FOR HIGHER STUDIES`, `NOT QUALIFIED`, or `OTHER` (custom text).
6. **Submit:**
   - If all clearances pass → click **Issue TC & Archive PDF** / **Issue CCC & Archive PDF**.
   - If clearance has pending items:
     - **College Admin:** Enter the **Admin Clearance Override Reason** and click **Admin Override & Issue PDF**.
     - **Office Staff (Maker):** Enter the **Reason for Requesting College Admin Approval** and click **Request College Admin Approval**. The request moves to **Pending Approvals**.

---

## 7. Workflow 2: Bulk Issue for a Graduated Cohort

Use **Bulk Issue (Cohort)** at graduation time to issue TC or CCC for an entire cleared batch in one run.

> **Important Rules for Bulk Issue:**
> - TC and CCC are always issued in **separate runs** (choose one type at a time).
> - Only **GRADUATED**, **profile-complete**, **clearance-passed** students without an active certificate are enabled for selection.
> - **Bulk Issue never allows Clearance Override or Date Override.** Uncleared or incomplete students are shown as blocked with exact reasons and must be handled individually via Single Issue.
> - Each student is processed in an isolated transaction—if one student fails, all other selected students still succeed.

### Step-by-Step Instructions

1. Click the **Bulk Issue (Cohort)** tab.
2. Select **Certificate Type** (`Transfer Certificate (TC)` or `Course Completion Certificate (CCC)`).
3. Select the **Graduated Cohort**. The preview table loads automatically showing each student's Graduation Verification badge (`System-Verified` or `Legacy / Manual`), auto-resolved Course Start Date, Preview Certificate No, and `Ready to Issue` vs blocker reasons.
4. Set the shared batch fields: **Batch Date of Leaving**, **Issue Date**, **Default Conduct**, and *(for TC)* **Reason for Leaving** & **Whether Qualified for Promotion**.
5. Use the header checkbox to select all eligible students (or select specific rows) and click **Issue Selected (N)**.
6. When the green **Bulk Run Complete** banner appears showing issued vs skipped/failed counts, click **Download Merged Print Pack (N)** to print all newly issued certificates as a single combined PDF.

---

## 8. Workflow 3: Pending Approvals (Maker–Checker Queue)

The **Pending Approvals** tab handles the 2-step Maker–Checker workflow for requests submitted by staff who do not hold Admin override/re-issue permissions.

```text
   MAKER (CERTIFICATE_ISSUE)          PENDING APPROVALS           CHECKER (ADMIN)
  ───────────────────────────        ───────────────────         ──────────────────
  [1] Issue TC/CCC with dues  ──►  CLEARANCE_OVERRIDE (PENDING) ──┐
                                   • Live 6-Point Clearance       │
                                   • Flags if dues INCREASED      ├──► Approve & Issue
                                                                  │    (APPROVED + PDF)
  [2] Request Edited Re-issue ──►  EDITED_REISSUE (PENDING)     ──┤
                                   • Side-by-side Field Diffs     ├──► Reject + Remarks
                                                                  │    (REJECTED)
  Maker or Admin clicks [Withdraw] ───────────────────────────────┴──► CANCELLED
                                                                       (Withdrawn)
```

### 8.1 Reviewing & Approving Requests (College Admin / Checker)

1. Open the **Pending Approvals** tab (the pill badge shows the count of `PENDING` requests).
2. Use the status dropdown to switch between **Pending Review**, **Approved**, **Rejected**, **Withdrawn**, or **All Requests**.
3. Inspect each pending card:
   - **For `CLEARANCE_OVERRIDE`:** Review the **Request Reason** and the **Live 6-Point Clearance Status** box (re-evaluated live when the tab loads).
     - **Stale Dues Delta Guard:** If the student's financial dues, unreturned library books, or hostel status **increased** since the Maker submitted the request, a red warning box appears and **Approve & Issue PDF** is disabled until you tick: *"I have reviewed the updated live dues and explicitly approve releasing this certificate."*
   - **For `EDITED_REISSUE`:** Review the **Request Reason** and the **Field Diff Table** (`Field | Previous | Proposed`), which highlights both edited certificate fields and any updated Student Profile fields (Name, Father's/Mother's Name, DOB, Register No).
4. Choose an action:
   - **Approve & Issue PDF:** Generates the certificate PDF, archives it in MinIO (superseding v1 if it was a re-issue), marks the request `APPROVED`, and records the resulting certificate number.
   - **Reject:** Opens a modal requiring mandatory **Rejection Remarks** and marks the request `REJECTED`. No certificate is issued.
   - **Withdraw:** Available to the **original requester** or **College Admin** while status is `PENDING`. Marks the request `CANCELLED` (Withdrawn).

### 8.2 Automatic Closure of Stale Requests
- If a student clears their pending dues later and someone issues their certificate directly (single or bulk), any open `PENDING` `CLEARANCE_OVERRIDE` request for that student and certificate type is **automatically closed** (`CANCELLED` — *"Auto-closed: certificate issued directly"*).
- Only **one** `PENDING` request per `(Student, Certificate Type, Request Type)` is allowed at a time.

---

## 9. Workflow 4: Printing, Reprinting & Print Packs

All printing flows through the **Certificate Print Preview Modal** and strictly streams the archived PDF from MinIO.

1. In **Certificates Register**, click the **Print** icon (`print`) on an active `ISSUED` row (or `download` on an archived `SUPERSEDED`/`CANCELLED` row).
2. The **Print Preview** modal loads the archived PDF in read-only mode. **Opening Preview never increments the reprint counter.**
3. Choose **Print Document** (opens the browser print dialog) or **Download PDF** (saves the `.pdf` file):
   - **First Official Print:** Recorded as `firstPrintedBy` / `firstPrintedAt`; **Reprints count stays `0`**. Requires `CERTIFICATE_ISSUE` or `CERTIFICATE_REPRINT`.
   - **Subsequent Prints (Reprints):** Increments **Reprints** (`reprintCount + 1`) and records `lastReprintedBy` / `lastReprintedAt`. Requires `CERTIFICATE_REPRINT`.
   - **Archived Copies (`SUPERSEDED` / `CANCELLED`):** Downloadable for audit/reference by any user with `CERTIFICATE_VIEW`.
4. **Merged Print Pack (Batch Print):**
   - Tick the checkboxes on up to **100 active `ISSUED` rows** in the Certificates Register.
   - Click **Print Pack (N)** in the top header to preview, print, or download all selected archived PDFs merged into one file (`Certificates_Print_Pack_YYYY-MM-DD.pdf`).

---

## 10. Workflow 5: Edited Re-issue, Version History & Cancellation

### When to Use Which Action

| Situation | Correct Action | What Happens to the Old PDF |
|---|---|---|
| Student lost their physical copy; **no details changed** | **Reprint** (`print` icon) | Same archived PDF is streamed; reprint count increments |
| Typo in name/DOB/conduct/dates; **details changed** | **Re-issue Edited Copy** (`edit_document` icon) | Old version marked `SUPERSEDED` (PDF kept in MinIO); new version **v+1** generated & marked `ISSUED` |
| Certificate issued in error to wrong student / should be voided | **Cancel Certificate** (`cancel` icon) | Marked `CANCELLED` (PDF kept in MinIO); student has no active certificate until a new one is issued |

### 10.1 Re-issuing an Edited Copy
1. If student identity details changed (Name, Father's/Mother's Name, DOB, University Register No), **update the Student Profile first**—Re-issue automatically refreshes these fields from the Student Profile.
2. On the active `ISSUED` row in **Certificates Register**, click the **Edit / Re-issue** icon (`edit_document`).
3. Update any certificate fields (`Date of Issue`, `Conduct`, `Reason for Leaving`, `Promotion Qualification`, and—if you have `CERTIFICATE_DATE_OVERRIDE`—`Course Start Date` or `Date of Leaving` with a mandatory Date Override Reason).
4. Enter the mandatory **Reason for Edited Re-issue**.
5. Click **Supersede & Issue v+1** *(College Admin)* or **Submit for College Admin Approval** *(Maker → lands in Pending Approvals)*.

### 10.2 Viewing Version History
- Click the **History** icon (`history`) on any row in **Certificates Register** to open the **Version History** slide-over drawer.
- It lists every version (`v1`, `v2`, ...) in descending order with status badges, issuer, dates, conduct, reprint counts, re-issue/cancellation reasons, and buttons to download any archived version.

### 10.3 Cancelling an Issued Certificate
- Users with `CERTIFICATE_CANCEL` can click the red **Cancel** icon (`cancel`) on any active `ISSUED` row, enter a mandatory **Cancellation Reason**, and confirm.
- The certificate status becomes `CANCELLED` (its PDF stays in MinIO for audit). If a new certificate is later issued for the same student and type, it automatically links to the prior chain as the next version.

---

## 11. Exporting the Certificates Register

Users with `CERTIFICATE_EXPORT` can export the currently filtered register view:

1. On the **Certificates Register** tab, apply any combination of **Search**, **Certificate Type**, and **Status** filters.
2. Click **Export Excel** (`certificates-register.xlsx`) or **Export PDF** (`certificates-register.pdf`) in the top-right header.

---

## 12. Troubleshooting & FAQs

| Issue / Message | Cause & Resolution |
|---|---|
| **Student does not appear in Issue TC / Issue CCC picker** | 1. Check the **Recent vs All** toggle—switch to **All** for students who exited more than 6 months ago.<br>2. Students who already have an active `ISSUED` TC/CCC are automatically excluded—use **Re-issue** on the Register instead.<br>3. Verify the student's status on Student Profile (`GRADUATED`/`WITHDRAWN`/`EXPELLED` for TC; `GRADUATED` only for CCC). |
| **Profile / Eligibility Requirements Incomplete** | Fix the listed missing fields on **Student Profile** (DOB, Parents' Names, Religion, Community, Register No), **Preferences → Courses** (Certificate Code / Short Name / Full Name), or **Preferences → Settings → Branding** (College Short Code / Affiliating University). |
| **Approve & Issue PDF button is disabled on a Clearance Override request** | Student dues or clearance blockers **increased** after the request was submitted. Review the updated live blockers and tick the explicit acknowledgement checkbox to enable approval. |
| **Cannot edit Course Start Date or Date of Leaving** | Auto-prefilled dates are locked unless your role has `CERTIFICATE_DATE_OVERRIDE`. Contact College Admin. |
| **Printed certificate does not align with pre-printed college letterhead** | Go to **Preferences → Settings → Branding → Certificate Print Settings**, set **Certificate Letterhead Mode** to `Pre-Printed Stationery (Leave Top Blank)`, and tune **Pre-Printed Top Margin (mm)** (20–120 mm, default 45 mm). |
| **Logo does not appear on the PDF certificate** | Upload a **PNG or JPG** logo in **Settings → Branding** (SVG logos are skipped by the PDF generator). |
| **Print button shows error on second print** | The first print is allowed with `CERTIFICATE_ISSUE`, but subsequent prints require `CERTIFICATE_REPRINT`. Ask your administrator to grant `CERTIFICATE_REPRINT`. |

---

**SKS College Of Nursing · OneCMS Documentation**
**Transfer Certificate (TC) & Course Completion Certificate (CCC) User Guide — v1.0**
