ALTER TABLE identity.khadem_profiles
    ADD COLUMN IF NOT EXISTS can_manage_exams boolean NOT NULL DEFAULT false;

ALTER TABLE identity.khadem_profiles
    ADD COLUMN IF NOT EXISTS can_manage_all_exam_levels boolean NOT NULL DEFAULT false;

ALTER TABLE identity.khadem_profiles_aud
    ADD COLUMN IF NOT EXISTS can_manage_exams boolean DEFAULT false;

ALTER TABLE identity.khadem_profiles_aud
    ADD COLUMN IF NOT EXISTS can_manage_all_exam_levels boolean DEFAULT false;

CREATE TABLE IF NOT EXISTS identity.khadem_responsible_deacons_levels (
    khadem_profile_id bigint NOT NULL,
    deacons_school_level_id bigint NOT NULL
);

CREATE TABLE IF NOT EXISTS identity.khadem_responsible_deacons_levels_aud (
    rev integer NOT NULL,
    revtype smallint,
    khadem_profile_id bigint NOT NULL,
    deacons_school_level_id bigint NOT NULL,
    PRIMARY KEY (rev, khadem_profile_id, deacons_school_level_id)
);

ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS exam_type varchar(32) NOT NULL DEFAULT 'ONLINE';

ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS passing_score numeric(8,2);

ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS results_published_at timestamp(6) with time zone;

ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS results_published_by_id uuid;

ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS result_visibility_mode varchar(32) NOT NULL DEFAULT 'SCORE_ONLY';

ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS show_correct_answers boolean NOT NULL DEFAULT false;

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS exam_type varchar(32) DEFAULT 'ONLINE';

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS passing_score numeric(8,2);

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS results_published_at timestamp(6) with time zone;

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS results_published_by_id uuid;

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS result_visibility_mode varchar(32) DEFAULT 'SCORE_ONLY';

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS show_correct_answers boolean DEFAULT false;

ALTER TABLE exams.exam_attempts
    ADD COLUMN IF NOT EXISTS entry_source varchar(32) NOT NULL DEFAULT 'ONLINE_SUBMISSION';

ALTER TABLE exams.exam_attempts
    ADD COLUMN IF NOT EXISTS grader_notes TEXT;

ALTER TABLE exams.exam_attempts
    ADD COLUMN IF NOT EXISTS absent_marked_at timestamp(6) with time zone;

ALTER TABLE exams.exam_attempts_aud
    ADD COLUMN IF NOT EXISTS entry_source varchar(32) DEFAULT 'ONLINE_SUBMISSION';

ALTER TABLE exams.exam_attempts_aud
    ADD COLUMN IF NOT EXISTS grader_notes TEXT;

ALTER TABLE exams.exam_attempts_aud
    ADD COLUMN IF NOT EXISTS absent_marked_at timestamp(6) with time zone;

CREATE INDEX IF NOT EXISTS idx_exams_results_published
    ON exams.exams (results_published_at);

CREATE INDEX IF NOT EXISTS idx_attempts_entry_source
    ON exams.exam_attempts (exam_id, entry_source);
