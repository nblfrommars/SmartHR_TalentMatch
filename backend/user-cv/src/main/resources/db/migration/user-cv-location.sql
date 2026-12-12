BEGIN;

ALTER TABLE public.cv_profile
    RENAME COLUMN work_location_id TO location_id;

ALTER TABLE public.cv_profile
    ADD COLUMN work_location_id bigint;

COMMIT;