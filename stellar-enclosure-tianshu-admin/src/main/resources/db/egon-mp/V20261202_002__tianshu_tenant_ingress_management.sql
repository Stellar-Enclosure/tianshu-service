CREATE TABLE public.ddc_tenant_ingress_desired_t0 (
    id bigint PRIMARY KEY CHECK (id > 0),
    tenant_id bigint NOT NULL CHECK (tenant_id > 0),
    create_user_id varchar(128) NOT NULL,
    create_time timestamptz NOT NULL,
    update_user_id varchar(128) NOT NULL,
    update_time timestamptz NOT NULL,
    deleted_at timestamp CHECK (deleted_at IS NULL),
    version bigint NOT NULL CHECK (version >= 0),
    config_item_id bigint NOT NULL CHECK (config_item_id > 0),
    revision bigint NOT NULL CHECK (revision > 0),
    change_id varchar(64) NOT NULL CHECK (length(change_id) > 0),
    material text NOT NULL CHECK (jsonb_typeof(material::jsonb) = 'object'),
    digest varchar(64) NOT NULL,
    state varchar(16) NOT NULL CHECK (state IN ('PUBLISHING', 'FAILED', 'SUPERSEDED')),
    attempt integer NOT NULL CHECK (attempt > 0),
    CONSTRAINT uk_ingress_desired_revision UNIQUE (tenant_id, config_item_id, revision),
    CONSTRAINT uk_ingress_desired_change UNIQUE (tenant_id, change_id),
    CONSTRAINT fk_ingress_desired_config_revision FOREIGN KEY (tenant_id, config_item_id, revision)
        REFERENCES public.ddc_config_version_t0 (tenant_id, config_id, config_revision),
    CONSTRAINT ck_ingress_desired_digest CHECK (encode(sha256(convert_to(material, 'UTF8')), 'hex') = digest)
);

CREATE TABLE public.ddc_tenant_ingress_intent_t0 (
    id bigint PRIMARY KEY CHECK (id > 0),
    tenant_id bigint NOT NULL CHECK (tenant_id > 0),
    create_user_id varchar(128) NOT NULL,
    create_time timestamptz NOT NULL,
    update_user_id varchar(128) NOT NULL,
    update_time timestamptz NOT NULL,
    deleted_at timestamp CHECK (deleted_at IS NULL),
    version bigint NOT NULL CHECK (version >= 0),
    environment varchar(32) NOT NULL CHECK (environment ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
    code varchar(32) NOT NULL CHECK (code ~ '^[a-z][a-z0-9-]{1,30}[a-z0-9]$'
        AND code NOT LIKE 'auth-%' AND strpos(code, '--') = 0
        AND code NOT IN ('portal', 'protal', 'jianshen', 'yuheng', 'tianshu', 'auth',
                         'admin', 'api', 'www', 'test', 'shoubing')),
    host varchar(64) NOT NULL CHECK (host = code || '.stellar.k8s.internal.egon.top'),
    auth_host varchar(69) NOT NULL CHECK (auth_host = 'auth-' || host),
    mode varchar(8) NOT NULL,
    requested_adopt_id bigint CHECK (requested_adopt_id > 0),
    initial_admin_subject varchar(128) CHECK (initial_admin_subject ~ '^[A-Za-z0-9._:@-]+$'),
    identity_tenant_id bigint CHECK (identity_tenant_id > 0),
    origin_change_id varchar(64) NOT NULL CHECK (length(origin_change_id) > 0),
    origin_revision bigint NOT NULL CHECK (origin_revision > 0),
    origin_definition text NOT NULL CHECK (jsonb_typeof(origin_definition::jsonb) = 'object'),
    origin_digest varchar(64) NOT NULL,
    fence bigint NOT NULL CHECK (fence > 0),
    revoked boolean NOT NULL,
    -- The three permanent keys share the physical PRIMARY. Canonical host derivation
    -- and the forbidden auth- code prefix separate the app and authentication namespaces.
    CONSTRAINT uk_ingress_intent_code UNIQUE (code),
    CONSTRAINT uk_ingress_intent_host UNIQUE (host),
    CONSTRAINT uk_ingress_intent_auth_host UNIQUE (auth_host),
    CONSTRAINT fk_ingress_intent_origin FOREIGN KEY (tenant_id, origin_change_id)
        REFERENCES public.ddc_tenant_ingress_desired_t0 (tenant_id, change_id) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_ingress_intent_origin_digest CHECK (
        encode(sha256(convert_to(origin_definition, 'UTF8')), 'hex') = origin_digest
    ),
    CONSTRAINT ck_ingress_intent_mode CHECK (
        (mode = 'create' AND requested_adopt_id IS NULL AND initial_admin_subject IS NOT NULL)
        OR (mode = 'adopt' AND requested_adopt_id IS NOT NULL AND initial_admin_subject IS NULL
            AND (identity_tenant_id IS NULL OR identity_tenant_id = requested_adopt_id))
    )
);

CREATE TABLE public.ddc_tenant_ingress_step_t0 (
    id bigint PRIMARY KEY CHECK (id > 0),
    tenant_id bigint NOT NULL CHECK (tenant_id > 0),
    create_user_id varchar(128) NOT NULL,
    create_time timestamptz NOT NULL,
    update_user_id varchar(128) NOT NULL,
    update_time timestamptz NOT NULL,
    deleted_at timestamp CHECK (deleted_at IS NULL),
    version bigint NOT NULL CHECK (version >= 0),
    change_id varchar(64) NOT NULL CHECK (length(change_id) > 0),
    code varchar(32) NOT NULL CHECK (length(code) >= 3),
    step varchar(64) NOT NULL CHECK (length(step) > 0),
    request_digest varchar(64) NOT NULL CHECK (request_digest ~ '^[0-9a-f]{64}$'),
    state varchar(9) NOT NULL,
    result text CHECK (jsonb_typeof(result::jsonb) = 'object'),
    error_code varchar(128) CHECK (length(error_code) > 0),
    CONSTRAINT uk_ingress_step_key UNIQUE (tenant_id, change_id, code, step),
    CONSTRAINT fk_ingress_step_desired FOREIGN KEY (tenant_id, change_id)
        REFERENCES public.ddc_tenant_ingress_desired_t0 (tenant_id, change_id),
    CONSTRAINT ck_ingress_step_outcome CHECK (
        (state = 'PENDING' AND result IS NULL AND error_code IS NULL)
        OR (state = 'FAILED' AND result IS NULL AND error_code IS NOT NULL)
        OR (state = 'SUCCEEDED' AND result IS NOT NULL AND error_code IS NULL)
    )
);

CREATE FUNCTION public.ddc_tenant_ingress_intent_guard() RETURNS trigger
LANGUAGE plpgsql AS $intent$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.identity_tenant_id IS NULL AND NEW.version = 0 THEN
            RETURN NEW;
        END IF;
    ELSIF TG_OP = 'UPDATE' THEN
        IF (NEW.id, NEW.tenant_id, NEW.create_user_id, NEW.create_time, NEW.environment, NEW.code,
            NEW.host, NEW.auth_host, NEW.mode, NEW.requested_adopt_id, NEW.initial_admin_subject,
            NEW.origin_change_id, NEW.origin_revision, NEW.origin_digest, NEW.origin_definition)
            IS NOT DISTINCT FROM
            (OLD.id, OLD.tenant_id, OLD.create_user_id, OLD.create_time, OLD.environment, OLD.code,
            OLD.host, OLD.auth_host, OLD.mode, OLD.requested_adopt_id, OLD.initial_admin_subject,
            OLD.origin_change_id, OLD.origin_revision, OLD.origin_digest, OLD.origin_definition)
            AND NEW.version - OLD.version = 1
            AND (NEW.identity_tenant_id IS NOT DISTINCT FROM OLD.identity_tenant_id OR OLD.identity_tenant_id IS NULL)
            AND (NEW.fence - OLD.fence = 1 OR (NEW.fence = OLD.fence AND NEW.revoked = OLD.revoked)) THEN
            RETURN NEW;
        END IF;
    END IF;
    RAISE EXCEPTION 'TENANT_INGRESS_INTENT_IMMUTABLE' USING ERRCODE = '23514';
END;
$intent$;

CREATE FUNCTION public.ddc_tenant_ingress_desired_guard() RETURNS trigger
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
                OR (OLD.state = 'PUBLISHING' AND NEW.state = 'FAILED' AND NEW.attempt = OLD.attempt)
                OR (OLD.state = 'FAILED' AND NEW.state = 'PUBLISHING' AND NEW.attempt - OLD.attempt = 1)
            ) THEN
            RETURN NEW;
        END IF;
    END IF;
    RAISE EXCEPTION 'TENANT_INGRESS_DESIRED_IMMUTABLE' USING ERRCODE = '23514';
END;
$desired$;

CREATE FUNCTION public.ddc_tenant_ingress_step_guard() RETURNS trigger
LANGUAGE plpgsql AS $step$
BEGIN
    IF TG_OP = 'INSERT' THEN
        IF NEW.state = 'PENDING' AND NEW.version = 0 THEN
            RETURN NEW;
        END IF;
    ELSIF TG_OP = 'UPDATE' THEN
        IF (NEW.id, NEW.tenant_id, NEW.create_user_id, NEW.create_time, NEW.change_id, NEW.code,
            NEW.step, NEW.request_digest) IS NOT DISTINCT FROM
            (OLD.id, OLD.tenant_id, OLD.create_user_id, OLD.create_time, OLD.change_id, OLD.code,
            OLD.step, OLD.request_digest)
            AND NEW.version - OLD.version = 1
            AND ((OLD.state = 'PENDING' AND NEW.state IN ('SUCCEEDED', 'FAILED'))
                OR (OLD.state = 'FAILED' AND NEW.state = 'PENDING')) THEN
            RETURN NEW;
        END IF;
    END IF;
    RAISE EXCEPTION 'TENANT_INGRESS_STEP_IMMUTABLE' USING ERRCODE = '23514';
END;
$step$;

CREATE TRIGGER ddc_tenant_ingress_intent_immutable
BEFORE INSERT OR UPDATE OR DELETE ON public.ddc_tenant_ingress_intent_t0
FOR EACH ROW EXECUTE FUNCTION public.ddc_tenant_ingress_intent_guard();

CREATE TRIGGER ddc_tenant_ingress_desired_immutable
BEFORE INSERT OR UPDATE OR DELETE ON public.ddc_tenant_ingress_desired_t0
FOR EACH ROW EXECUTE FUNCTION public.ddc_tenant_ingress_desired_guard();

CREATE TRIGGER ddc_tenant_ingress_step_immutable
BEFORE INSERT OR UPDATE OR DELETE ON public.ddc_tenant_ingress_step_t0
FOR EACH ROW EXECUTE FUNCTION public.ddc_tenant_ingress_step_guard();
