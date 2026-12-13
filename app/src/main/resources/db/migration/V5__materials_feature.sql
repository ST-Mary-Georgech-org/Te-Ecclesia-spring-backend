CREATE SCHEMA IF NOT EXISTS materials;

ALTER TABLE identity.khadem_profiles
    ADD COLUMN IF NOT EXISTS can_manage_materials boolean NOT NULL DEFAULT false;

ALTER TABLE identity.khadem_profiles_aud
    ADD COLUMN IF NOT EXISTS can_manage_materials boolean DEFAULT false;

CREATE TABLE IF NOT EXISTS materials.materials (
    id bigserial PRIMARY KEY,
    title varchar(255) NOT NULL,
    description text NULL,
    level_id bigint NOT NULL REFERENCES identity.deacons_school_levels(id),
    topic_id bigint NULL REFERENCES exams.question_topics(id),
    lesson_id bigint NULL REFERENCES exams.question_topic_lessons(id),
    linked_exam_id bigint NULL REFERENCES exams.exams(id),
    status varchar(32) NOT NULL DEFAULT 'DRAFT',
    pinned_by_admin boolean NOT NULL DEFAULT false,
    scheduled_publish_at timestamp(6) with time zone NULL,
    published_at timestamp(6) with time zone NULL,
    archived_at timestamp(6) with time zone NULL,
    archived_by uuid NULL,
    notify_on_publish boolean NOT NULL DEFAULT false,
    notification_sent_at timestamp(6) with time zone NULL,
    created_by uuid NOT NULL,
    updated_by uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL,
    updated_at timestamp(6) with time zone NOT NULL
);

CREATE TABLE IF NOT EXISTS materials.materials_aud (
    id bigint NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    title varchar(255),
    description text,
    level_id bigint,
    topic_id bigint,
    lesson_id bigint,
    linked_exam_id bigint,
    status varchar(32),
    pinned_by_admin boolean,
    scheduled_publish_at timestamp(6) with time zone,
    published_at timestamp(6) with time zone,
    archived_at timestamp(6) with time zone,
    archived_by uuid,
    notify_on_publish boolean,
    notification_sent_at timestamp(6) with time zone,
    created_by uuid,
    updated_by uuid,
    created_at timestamp(6) with time zone,
    updated_at timestamp(6) with time zone,
    PRIMARY KEY (rev, id)
);

CREATE TABLE IF NOT EXISTS materials.material_target_years (
    material_id bigint NOT NULL REFERENCES materials.materials(id) ON DELETE CASCADE,
    year_id bigint NOT NULL REFERENCES identity.deacons_school_years(id),
    PRIMARY KEY (material_id, year_id)
);

CREATE TABLE IF NOT EXISTS materials.material_target_years_aud (
    rev integer NOT NULL,
    revtype smallint,
    material_id bigint NOT NULL,
    year_id bigint NOT NULL,
    PRIMARY KEY (rev, material_id, year_id)
);

CREATE TABLE IF NOT EXISTS materials.material_attachments (
    id bigserial PRIMARY KEY,
    material_id bigint NOT NULL REFERENCES materials.materials(id) ON DELETE CASCADE,
    attachment_type varchar(32) NOT NULL,
    title varchar(255) NOT NULL,
    display_order integer NOT NULL DEFAULT 0,
    storage_path varchar(1024) NULL,
    external_url text NULL,
    link_provider varchar(32) NULL,
    original_file_name varchar(512) NULL,
    mime_type varchar(255) NULL,
    file_size_bytes bigint NOT NULL DEFAULT 0,
    duration_seconds integer NULL,
    uploaded_by uuid NOT NULL,
    created_at timestamp(6) with time zone NOT NULL
);

CREATE TABLE IF NOT EXISTS materials.material_attachments_aud (
    id bigint NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    material_id bigint,
    attachment_type varchar(32),
    title varchar(255),
    display_order integer,
    storage_path varchar(1024),
    external_url text,
    link_provider varchar(32),
    original_file_name varchar(512),
    mime_type varchar(255),
    file_size_bytes bigint,
    duration_seconds integer,
    uploaded_by uuid,
    created_at timestamp(6) with time zone,
    PRIMARY KEY (rev, id)
);

CREATE TABLE IF NOT EXISTS materials.material_student_states (
    id uuid PRIMARY KEY,
    material_id bigint NOT NULL REFERENCES materials.materials(id) ON DELETE CASCADE,
    user_id uuid NOT NULL,
    first_opened_at timestamp(6) with time zone NULL,
    last_opened_at timestamp(6) with time zone NULL,
    open_count integer NOT NULL DEFAULT 0,
    download_count integer NOT NULL DEFAULT 0,
    link_click_count integer NOT NULL DEFAULT 0,
    studied_at timestamp(6) with time zone NULL,
    bookmarked_at timestamp(6) with time zone NULL,
    CONSTRAINT uk_material_student_states_material_user UNIQUE (material_id, user_id)
);

CREATE TABLE IF NOT EXISTS materials.material_attachment_interactions (
    id uuid PRIMARY KEY,
    attachment_id bigint NOT NULL REFERENCES materials.material_attachments(id) ON DELETE CASCADE,
    material_id bigint NOT NULL REFERENCES materials.materials(id) ON DELETE CASCADE,
    user_id uuid NOT NULL,
    open_count integer NOT NULL DEFAULT 0,
    download_count integer NOT NULL DEFAULT 0,
    first_interacted_at timestamp(6) with time zone NOT NULL,
    last_interacted_at timestamp(6) with time zone NOT NULL,
    CONSTRAINT uk_material_attachment_interactions_att_user UNIQUE (attachment_id, user_id)
);

CREATE TABLE IF NOT EXISTS materials.material_activity_logs (
    id bigserial PRIMARY KEY,
    material_id_snapshot bigint NOT NULL,
    material_title_snapshot varchar(255) NOT NULL,
    level_id bigint NOT NULL,
    actor_user_id uuid NOT NULL,
    action varchar(32) NOT NULL,
    details text NULL,
    created_at timestamp(6) with time zone NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_materials_level_status_published
    ON materials.materials (level_id, status, published_at DESC);

CREATE INDEX IF NOT EXISTS idx_materials_scheduled_status
    ON materials.materials (status, scheduled_publish_at);

CREATE INDEX IF NOT EXISTS idx_material_attachments_material_order
    ON materials.material_attachments (material_id, display_order);

CREATE INDEX IF NOT EXISTS idx_material_student_states_material_user
    ON materials.material_student_states (material_id, user_id);

CREATE INDEX IF NOT EXISTS idx_material_student_states_user
    ON materials.material_student_states (user_id);

CREATE INDEX IF NOT EXISTS idx_material_attachment_interactions_material
    ON materials.material_attachment_interactions (material_id);

CREATE INDEX IF NOT EXISTS idx_material_activity_logs_level_created
    ON materials.material_activity_logs (level_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_material_activity_logs_material_created
    ON materials.material_activity_logs (material_id_snapshot, created_at DESC);
