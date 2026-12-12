ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS duration_minutes integer NULL;

ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS resource_url varchar(2048) NULL;

ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS resource_label varchar(255) NULL;

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS duration_minutes integer NULL;

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS resource_url varchar(2048) NULL;

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS resource_label varchar(255) NULL;

ALTER TABLE exams.exam_attempts
    ADD COLUMN IF NOT EXISTS resource_link_opened_at timestamp with time zone NULL;

ALTER TABLE exams.exam_attempts
    ADD COLUMN IF NOT EXISTS resource_link_copied_at timestamp with time zone NULL;

ALTER TABLE exams.exam_attempts_aud
    ADD COLUMN IF NOT EXISTS resource_link_opened_at timestamp with time zone NULL;

ALTER TABLE exams.exam_attempts_aud
    ADD COLUMN IF NOT EXISTS resource_link_copied_at timestamp with time zone NULL;
