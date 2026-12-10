ALTER TABLE exams.exams
    ADD COLUMN IF NOT EXISTS show_question_points boolean NOT NULL DEFAULT false;

ALTER TABLE exams.exams_aud
    ADD COLUMN IF NOT EXISTS show_question_points boolean DEFAULT false;
