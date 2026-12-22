-- Backfill NULL students.course_id so certificate issuance and other course-aware flows
-- work consistently for legacy students created before course auto-resolution.

-- 1. Backfill from assigned cohort's course
UPDATE students s
SET course_id = c.course_id
FROM cohorts c
WHERE s.cohort_id = c.id
  AND s.course_id IS NULL
  AND c.course_id IS NOT NULL;

-- 2. Backfill from program when the program maps unambiguously to a single active course
UPDATE students s
SET course_id = single_active.course_id
FROM (
    SELECT program_id, MIN(id) AS course_id
    FROM courses
    WHERE is_active = TRUE
    GROUP BY program_id
    HAVING COUNT(*) = 1
) single_active
WHERE s.program_id = single_active.program_id
  AND s.course_id IS NULL;

-- 3. Fallback: single course under program (even if inactive) when still NULL
UPDATE students s
SET course_id = single_any.course_id
FROM (
    SELECT program_id, MIN(id) AS course_id
    FROM courses
    GROUP BY program_id
    HAVING COUNT(*) = 1
) single_any
WHERE s.program_id = single_any.program_id
  AND s.course_id IS NULL;
