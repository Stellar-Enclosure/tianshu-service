ALTER TABLE public.ddc_tenant_ingress_desired_t0
    DROP CONSTRAINT ddc_tenant_ingress_desired_t0_state_check,
    ADD CONSTRAINT ck_ingress_desired_route_state CHECK (state IN ('PUBLISHING', 'FAILED', 'SUCCESS', 'SUPERSEDED'));

ALTER TABLE public.ddc_tenant_ingress_snapshot_t0
    ADD COLUMN drain_observed_at timestamptz,
    ADD COLUMN retired_at timestamptz,
    ADD CONSTRAINT ck_ingress_snapshot_route_drain CHECK (
        (drain_observed_at IS NULL OR state = 'REVOKED')
        AND (retired_at IS NULL OR (drain_observed_at IS NOT NULL AND retired_at >= drain_observed_at + interval '18 seconds'))
    );

CREATE INDEX idx_ingress_snapshot_retained
    ON public.ddc_tenant_ingress_snapshot_t0 (tenant_id, binding_id, revision)
    WHERE deleted_at IS NULL AND retired_at IS NULL;

CREATE OR REPLACE FUNCTION public.ddc_tenant_ingress_desired_guard() RETURNS trigger
LANGUAGE plpgsql AS $desired$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.state = 'PUBLISHING' AND NEW.attempt = 1 AND NEW.version = 0 THEN
            RETURN NEW;
        END IF;
    ELSIF TG_OP = 'UPDATE' THEN
        IF (NEW.id, NEW.tenant_id, NEW.create_user_id, NEW.create_time, NEW.config_item_id,
            NEW.revision, NEW.change_id, NEW.material, NEW.digest) IS NOT DISTINCT FROM
            (OLD.id, OLD.tenant_id, OLD.create_user_id, OLD.create_time, OLD.config_item_id,
            OLD.revision, OLD.change_id, OLD.material, OLD.digest)
            AND NEW.version - OLD.version = 1
            AND (
                (OLD.state IN ('PUBLISHING', 'FAILED') AND NEW.state = 'SUPERSEDED' AND NEW.attempt = OLD.attempt)
                OR (OLD.state = 'PUBLISHING' AND NEW.state IN ('FAILED', 'SUCCESS') AND NEW.attempt = OLD.attempt)
                OR (OLD.state = 'SUCCESS' AND NEW.state = 'FAILED' AND NEW.attempt = OLD.attempt)
                OR (OLD.state = 'FAILED' AND NEW.state = 'PUBLISHING' AND NEW.attempt - OLD.attempt = 1)
            ) THEN
            RETURN NEW;
        END IF;
    END IF;
    RAISE EXCEPTION 'TENANT_INGRESS_DESIRED_IMMUTABLE' USING ERRCODE = '23514';
END;
$desired$;

CREATE OR REPLACE FUNCTION public.ddc_tenant_ingress_snapshot_guard() RETURNS trigger
LANGUAGE plpgsql AS $snapshot$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'TENANT_INGRESS_SNAPSHOT_IMMUTABLE' USING ERRCODE = '23514';
    END IF;
    IF TG_OP = 'INSERT' THEN
        IF NEW.drain_observed_at IS NOT NULL OR NEW.retired_at IS NOT NULL THEN
            RAISE EXCEPTION 'TENANT_INGRESS_SNAPSHOT_IMMUTABLE' USING ERRCODE = '23514';
        END IF;
        RETURN NEW;
    END IF;
    IF (NEW.id, NEW.tenant_id, NEW.binding_id, NEW.revision, NEW.fence, NEW.digest, NEW.material,
        NEW.create_user_id, NEW.create_time)
        IS DISTINCT FROM (OLD.id, OLD.tenant_id, OLD.binding_id, OLD.revision, OLD.fence, OLD.digest, OLD.material,
                          OLD.create_user_id, OLD.create_time)
        OR (OLD.state = 'REVOKED' AND NEW.state <> 'REVOKED')
        OR (OLD.state = 'SERVING' AND NEW.state = 'PREPARED')
        OR OLD.retired_at IS NOT NULL
        OR (OLD.drain_observed_at IS NOT NULL AND NEW.drain_observed_at IS DISTINCT FROM OLD.drain_observed_at)
        OR (OLD.drain_observed_at IS NULL AND NEW.drain_observed_at IS NOT NULL
            AND (OLD.state <> 'REVOKED' OR NEW.drain_observed_at <> statement_timestamp()
                OR NEW.version - OLD.version <> 1))
        OR (NEW.retired_at IS NOT NULL AND (OLD.drain_observed_at IS NULL
            OR NEW.retired_at <> statement_timestamp() OR NEW.version - OLD.version <> 1)) THEN
        RAISE EXCEPTION 'TENANT_INGRESS_SNAPSHOT_IMMUTABLE' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$snapshot$;

CREATE OR REPLACE TRIGGER ddc_tenant_ingress_snapshot_immutable
BEFORE INSERT OR UPDATE OR DELETE ON public.ddc_tenant_ingress_snapshot_t0
FOR EACH ROW EXECUTE FUNCTION public.ddc_tenant_ingress_snapshot_guard();
