# Fee Explorer Missing Term — Live Server SQL Audit Checklist

## 1. Background & Root Cause Summary

In the **Fee Explorer** screen (`/student-fees`), the **Term** badge (`· Term <N>`) under the Program column is populated as follows:

1. **Backend (`FeeExplorerService.resolveCurrentTerms()`)** queries `student_term_enrollments` for rows matching `status = 'ENROLLED'` and takes `MAX(term_number)` per student.
2. **Frontend (`FeeExplorerComponent.formatAcademicMeta()`)** only renders `Term <N>` when `currentTermNumber` is non-null.
3. **Enrollment Generation (`StudentTermEnrollmentServiceImpl.generateEnrollmentsForTermInstance()`)** loops over `cohorts` where `status = 'ACTIVE'` and queries `students` by `cohort_id` and `status = 'ACTIVE'`.

Because of this chain, a student in Fee Explorer will **not show a Term** if any of the following is true:

- The student has **no `ENROLLED` row** in `student_term_enrollments`.
- Most commonly, `students.cohort_id` is `NULL` (often for students admitted after migration `V215__assign_students_to_cohorts.sql` ran and before cohort auto-assignment was wired into the admission flow), causing term enrollment generation and fee finalization sync to skip the student.
- Occasionally, `students.course_id` is also `NULL`, or the student's cohort is not `ACTIVE`, or enrollment generation was never re-run after late admissions.

---

## 2. Safety First (Read-Only Session Setup)

All queries in **Section 3 (Steps 1–7)** are strictly `SELECT`-only. For extra safety on a live server, open a read-only `psql` session inside the Postgres Docker container:

```bash
docker exec -it cms-postgres psql -U cms -d cmsdb
```

Once inside `psql`, enable read-only mode for the entire audit session:

```sql
SET default_transaction_read_only = on;
```

> Any accidental write statement in this session will be rejected by PostgreSQL.

---

## 3. Step-by-Step Read-Only Audit Checklist

### Step 1 — Overall Health Summary by Student Status

Checks total students vs. students with `cohort_id`, `course_id`, and an `ENROLLED` row in `student_term_enrollments`.

```sql
SELECT
    s.status,
    COUNT(*)                        AS total_students,
    COUNT(s.cohort_id)              AS has_cohort,
    COUNT(s.course_id)              AS has_course,
    COUNT(DISTINCT ste.student_id)  AS has_enrolled_term,
    COUNT(*) - COUNT(DISTINCT ste.student_id) AS missing_enrolled_term
FROM students s
LEFT JOIN student_term_enrollments ste
       ON ste.student_id = s.id
      AND ste.status = 'ENROLLED'
GROUP BY s.status
ORDER BY s.status;
```

**What to look for:**
- For `ACTIVE` (and `ON_LEAVE`, if applicable), `missing_enrolled_term` should be **`0`**, and `has_cohort` should equal `total_students`.
- `GRADUATED` / `WITHDRAWN` / `INACTIVE` students normally have `0` `ENROLLED` terms.

---

### Step 2 — Verify Open / Active Term Instances

Confirms which `term_instances` are currently `OPEN` and which `academic_years` row is marked `is_current = true`.

```sql
SELECT
    ti.id           AS term_instance_id,
    ay.id           AS academic_year_id,
    ay.name         AS academic_year,
    ay.is_current   AS ay_is_current,
    ti.term_type,
    ti.start_date,
    ti.end_date,
    ti.status       AS term_status,
    COUNT(ste.id) FILTER (WHERE ste.status = 'ENROLLED') AS enrolled_count,
    COUNT(ste.id)   AS total_enrollment_rows
FROM term_instances ti
JOIN academic_years ay ON ay.id = ti.academic_year_id
LEFT JOIN student_term_enrollments ste ON ste.term_instance_id = ti.id
GROUP BY ti.id, ay.id, ay.name, ay.is_current, ti.term_type, ti.start_date, ti.end_date, ti.status
ORDER BY ti.start_date DESC, ti.id DESC;
```

**What to look for:**
- Identify the current `OPEN` `term_instance_id` (you will need this ID if you later run enrollment generation).
- Verify there are no stale `OPEN` term instances from past academic years with leftover `ENROLLED` rows.

---

### Step 3 — List All Fee Explorer Students Missing `Term`

Lists every student in Fee Explorer's default scope (`ACTIVE` and `ON_LEAVE`) who has **no `ENROLLED` row** in `student_term_enrollments` — these are the exact students whose `Term` is blank in `/student-fees`.

```sql
SELECT
    s.id                                AS student_id,
    s.roll_number,
    TRIM(CONCAT(s.first_name, ' ', COALESCE(s.last_name, ''))) AS student_name,
    s.status                            AS student_status,
    s.program_id,
    p.name                              AS program_name,
    s.course_id,
    s.cohort_id,
    s.year_of_study,
    s.created_at::date                  AS created_date,
    STRING_AGG(DISTINCT ste_any.status, ', ') AS other_enrollment_statuses
FROM students s
LEFT JOIN programs p ON p.id = s.program_id
LEFT JOIN student_term_enrollments ste_enr
       ON ste_enr.student_id = s.id
      AND ste_enr.status = 'ENROLLED'
LEFT JOIN student_term_enrollments ste_any
       ON ste_any.student_id = s.id
WHERE s.status IN ('ACTIVE', 'ON_LEAVE')
  AND ste_enr.id IS NULL
GROUP BY s.id, s.roll_number, s.first_name, s.last_name, s.status,
         s.program_id, p.name, s.course_id, s.cohort_id, s.year_of_study, s.created_at::date
ORDER BY s.roll_number NULLS LAST, s.id;
```

**What to look for:**
- If this returns **0 rows**, your live server has no missing-Term records in Fee Explorer's default view.
- If rows are returned, continue to Steps 4–6 to classify and inspect them.

---

### Step 4 — Classify the Root Cause Bucket for Each Affected Student

Groups every affected student from Step 3 into an exact root-cause category so you know whether it is a missing `cohort_id`, missing `course_id`, inactive cohort, or simply un-generated enrollment.

```sql
SELECT
    CASE
        WHEN s.cohort_id IS NULL AND s.course_id IS NULL
            THEN '1_MISSING_COHORT_AND_COURSE'
        WHEN s.cohort_id IS NULL AND s.course_id IS NOT NULL
            THEN '2_MISSING_COHORT_ONLY'
        WHEN co.status IS DISTINCT FROM 'ACTIVE'
            THEN '3_COHORT_NOT_ACTIVE (' || COALESCE(co.status, 'UNKNOWN') || ')'
        ELSE '4_ACTIVE_COHORT_BUT_NO_ENROLLED_TERM'
    END AS issue_bucket,
    COUNT(*) AS student_count
FROM students s
LEFT JOIN cohorts co ON co.id = s.cohort_id
LEFT JOIN student_term_enrollments ste
       ON ste.student_id = s.id
      AND ste.status = 'ENROLLED'
WHERE s.status IN ('ACTIVE', 'ON_LEAVE')
  AND ste.id IS NULL
GROUP BY 1
ORDER BY 1;
```

**How to interpret each bucket:**
1. **`1_MISSING_COHORT_AND_COURSE`**: Both `course_id` and `cohort_id` are `NULL` (same pattern as test student `959652023004`).
2. **`2_MISSING_COHORT_ONLY`**: `course_id` is set, only `cohort_id` is `NULL`.
3. **`3_COHORT_NOT_ACTIVE`**: Student is linked to a cohort whose status is not `ACTIVE` (e.g., `GRADUATED`/`ARCHIVED`), so enrollment generation skipped it.
4. **`4_ACTIVE_COHORT_BUT_NO_ENROLLED_TERM`**: Student already has an `ACTIVE` cohort, but enrollment generation was not run for them (or their enrollment row was changed to another status).

---

### Step 5 — Preview Expected `course_id` and `cohort_id` for `NULL`-Cohort Students (Ambiguity-Safe)

Uses the same matching rule as `V215__assign_students_to_cohorts.sql` (`students` → `admissions` → `courses` → `cohorts`) and explicitly flags any ambiguous multi-course programs or missing prerequisite rows so nothing is inferred blindly.

```sql
WITH program_course_counts AS (
    SELECT
        program_id,
        COUNT(*) FILTER (WHERE is_active = true) AS active_course_count,
        MIN(id)  FILTER (WHERE is_active = true) AS single_active_course_id,
        COUNT(*)                                 AS total_course_count,
        MIN(id)                                  AS single_course_id
    FROM courses
    GROUP BY program_id
),
resolved AS (
    SELECT
        s.id                                AS student_id,
        s.roll_number,
        TRIM(CONCAT(s.first_name, ' ', COALESCE(s.last_name, ''))) AS student_name,
        s.program_id,
        s.course_id                         AS current_course_id,
        COALESCE(
            s.course_id,
            CASE
                WHEN pcc.active_course_count = 1 THEN pcc.single_active_course_id
                WHEN pcc.total_course_count  = 1 THEN pcc.single_course_id
                ELSE NULL
            END
        )                                   AS inferred_course_id,
        pcc.active_course_count,
        a.id                                AS admission_id,
        a.joining_academic_year_id,
        ay.name                             AS joining_academic_year
    FROM students s
    LEFT JOIN admissions a              ON a.student_id = s.id
    LEFT JOIN academic_years ay         ON ay.id = a.joining_academic_year_id
    LEFT JOIN program_course_counts pcc ON pcc.program_id = s.program_id
    WHERE s.status IN ('ACTIVE', 'ON_LEAVE')
      AND s.cohort_id IS NULL
)
SELECT
    r.student_id,
    r.roll_number,
    r.student_name,
    r.program_id,
    r.current_course_id,
    r.inferred_course_id,
    r.joining_academic_year,
    co.id           AS matched_cohort_id,
    co.cohort_code  AS matched_cohort_code,
    co.status       AS matched_cohort_status,
    CASE
        WHEN r.admission_id IS NULL                       THEN 'BLOCKED: NO_ADMISSION_ROW'
        WHEN r.inferred_course_id IS NULL                 THEN 'MANUAL_REVIEW: MULTI_COURSE_PROGRAM'
        WHEN co.id IS NULL                                THEN 'BLOCKED: NO_COHORT_FOR_COURSE_AND_YEAR'
        WHEN co.status <> 'ACTIVE'                        THEN 'MANUAL_REVIEW: MATCHED_COHORT_NOT_ACTIVE'
        ELSE 'READY_TO_BACKFILL'
    END AS match_status
FROM resolved r
LEFT JOIN cohorts co
       ON co.course_id = r.inferred_course_id
      AND co.admission_academic_year_id = r.joining_academic_year_id
ORDER BY match_status, r.roll_number NULLS LAST, r.student_id;
```

**What to look for:**
- Rows marked **`READY_TO_BACKFILL`** have an unambiguous 1-to-1 course and active cohort match.
- Any row marked **`MANUAL_REVIEW`** or **`BLOCKED`** must be verified with the academic/admissions team before updating.

---

### Step 6 — Related Data-Integrity Checks

#### 6a. Fee Allocation Status of Affected Students
Checks whether the missing-Term students already have `FINALIZED` or `DRAFT` fee allocations.

```sql
SELECT
    s.id            AS student_id,
    s.roll_number,
    s.cohort_id,
    sfa.id          AS allocation_id,
    sfa.status      AS allocation_status,
    sfa.net_fee,
    sfa.finalized_at
FROM students s
LEFT JOIN student_term_enrollments ste
       ON ste.student_id = s.id
      AND ste.status = 'ENROLLED'
LEFT JOIN student_fee_allocations sfa
       ON sfa.student_id = s.id
WHERE s.status IN ('ACTIVE', 'ON_LEAVE')
  AND ste.id IS NULL
ORDER BY s.roll_number NULLS LAST, s.id;
```

#### 6b. Students with Multiple `ENROLLED` Term Rows (Stale Term Check)
`FeeExplorerService` picks `MAX(term_number)` if a student has multiple `ENROLLED` rows. This check flags any student with more than one active `ENROLLED` row.

```sql
SELECT
    s.id                                AS student_id,
    s.roll_number,
    COUNT(ste.id)                       AS enrolled_row_count,
    STRING_AGG(
        'ti=' || ste.term_instance_id || ':term=' || ste.term_number,
        ', ' ORDER BY ste.term_number
    )                                   AS enrolled_terms
FROM students s
JOIN student_term_enrollments ste
  ON ste.student_id = s.id
 AND ste.status = 'ENROLLED'
GROUP BY s.id, s.roll_number
HAVING COUNT(ste.id) > 1
ORDER BY s.roll_number;
```

#### 6c. `year_of_study` Drift Between `students` and `student_term_enrollments`
Checks if any `ENROLLED` student has a different `year_of_study` on `students` vs. `student_term_enrollments`.

```sql
SELECT
    s.id                    AS student_id,
    s.roll_number,
    s.year_of_study         AS student_year_of_study,
    ste.year_of_study       AS enrollment_year_of_study,
    ste.term_number,
    ste.term_instance_id
FROM students s
JOIN student_term_enrollments ste
  ON ste.student_id = s.id
 AND ste.status = 'ENROLLED'
WHERE s.status IN ('ACTIVE', 'ON_LEAVE')
  AND s.year_of_study IS DISTINCT FROM ste.year_of_study
ORDER BY s.roll_number;
```

---

### Step 7 — Single-Student Deep-Dive Template

Replace `'YOUR_ROLL_NUMBER'` with any specific roll number reported by users to inspect all relevant tables in one go.

```sql
-- 1. Student core + cohort + course
SELECT
    s.id, s.roll_number, s.first_name, s.last_name, s.status,
    s.program_id, s.course_id, s.cohort_id, s.year_of_study,
    s.admission_number, s.created_at,
    co.cohort_code, co.status AS cohort_status
FROM students s
LEFT JOIN cohorts co ON co.id = s.cohort_id
WHERE s.roll_number = 'YOUR_ROLL_NUMBER';

-- 2. Admission record
SELECT a.id, a.student_id, a.joining_academic_year_id, ay.name AS joining_year,
       a.enquiry_id, a.application_date, a.created_at
FROM admissions a
JOIN students s ON s.id = a.student_id
LEFT JOIN academic_years ay ON ay.id = a.joining_academic_year_id
WHERE s.roll_number = 'YOUR_ROLL_NUMBER';

-- 3. All term enrollment rows (any status)
SELECT ste.id, ste.student_id, ste.term_instance_id, ti.term_type, ti.status AS ti_status,
       ste.cohort_id, ste.term_number, ste.year_of_study, ste.status, ste.created_at
FROM student_term_enrollments ste
JOIN students s ON s.id = ste.student_id
LEFT JOIN term_instances ti ON ti.id = ste.term_instance_id
WHERE s.roll_number = 'YOUR_ROLL_NUMBER'
ORDER BY ste.id;

-- 4. Fee allocation
SELECT sfa.id, sfa.student_id, sfa.status, sfa.total_fee, sfa.net_fee, sfa.finalized_at
FROM student_fee_allocations sfa
JOIN students s ON s.id = sfa.student_id
WHERE s.roll_number = 'YOUR_ROLL_NUMBER';
```

---

## 4. Reference: Post-Audit Remediation Guide (Optional)

> [!CAUTION]
> **Do not run anything in this section until:**
> 1. You have completed **Steps 1–6** above and verified every affected row.
> 2. You have taken a fresh database backup (`pg_dump`) of your live server.
> 3. Every target student shows `match_status = 'READY_TO_BACKFILL'` in **Step 5**.

### Phase A — Backfill `course_id` and `cohort_id` (Inside a Reviewable Transaction)

Open a normal (read-write) `psql` session and run the updates inside a `BEGIN;` block. Inspect the `RETURNING` output before deciding to `COMMIT;` or `ROLLBACK;`.

```sql
BEGIN;

-- A1. Backfill course_id ONLY for ACTIVE/ON_LEAVE students with NULL course_id
--     whose program has exactly ONE active course.
WITH single_course_programs AS (
    SELECT program_id, MIN(id) AS course_id
    FROM courses
    WHERE is_active = true
    GROUP BY program_id
    HAVING COUNT(*) = 1
)
UPDATE students s
SET    course_id = scp.course_id
FROM   single_course_programs scp
WHERE  s.program_id = scp.program_id
  AND  s.course_id IS NULL
  AND  s.status IN ('ACTIVE', 'ON_LEAVE')
RETURNING s.id, s.roll_number, s.course_id;

-- A2. Backfill cohort_id ONLY for ACTIVE/ON_LEAVE students with NULL cohort_id
--     matching (students.course_id + admissions.joining_academic_year_id -> active cohort).
UPDATE students s
SET    cohort_id = co.id
FROM   admissions a
JOIN   cohorts co
       ON co.admission_academic_year_id = a.joining_academic_year_id
      AND co.status = 'ACTIVE'
WHERE  a.student_id = s.id
  AND  co.course_id = s.course_id
  AND  s.cohort_id IS NULL
  AND  s.status IN ('ACTIVE', 'ON_LEAVE')
RETURNING s.id, s.roll_number, s.course_id, s.cohort_id;

-- Review the RETURNING rows carefully!
-- If everything matches your Step 5 preview, run: COMMIT;
-- Otherwise, run: ROLLBACK;
```

### Phase B — Generate Missing Term Enrollments (Idempotent)

Once `cohort_id` is populated and committed, trigger the backend's idempotent enrollment generator for the current `OPEN` `term_instance_id` (found in **Step 2**):

- **API Endpoint** (requires `ADMISSION_CREATE` permission):
  ```http
  POST /api/v1/student-term-enrollments/generate?termInstanceId=<OPEN_TERM_INSTANCE_ID>
  ```
- **Behavior**: Skips all students who already have a `student_term_enrollments` row for that `term_instance_id`, and inserts `status = 'ENROLLED'` with the computed `term_number` and `year_of_study` for newly linked `ACTIVE` students.
- **Response**: `{ "enrollmentsCreated": <N> }`

### Phase C — Post-Fix Verification

Re-run **Step 1** and **Step 3** in a read-only session to confirm:
- `missing_enrolled_term = 0` for `ACTIVE` students.
- The previously affected roll numbers now display `Term <N>` in the **Fee Explorer** screen (`/student-fees`).
