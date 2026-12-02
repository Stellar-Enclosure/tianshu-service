CREATE TABLE public.ddc_tenant_ingress_binding_t0 (
    id bigint PRIMARY KEY CHECK (id > 0),
    tenant_id bigint NOT NULL CHECK (tenant_id > 0),
    create_user_id varchar(128) NOT NULL,
    create_time timestamptz NOT NULL,
    update_user_id varchar(128) NOT NULL,
    update_time timestamptz NOT NULL,
    deleted_at timestamp CHECK (deleted_at IS NULL),
    version bigint NOT NULL CHECK (version >= 0),
    environment varchar(32) NOT NULL CHECK (environment ~ '^[a-z0-9][a-z0-9-]{0,31}$'),
    host varchar(64) NOT NULL CHECK (host ~ '^[a-z][a-z0-9-]{1,30}[a-z0-9][.]stellar[.]k8s[.]internal[.]egon[.]top$'
        AND host NOT LIKE 'auth-%' AND strpos(host, '--') = 0),
    identity_tenant_id bigint NOT NULL CHECK (identity_tenant_id > 0),
    fence bigint NOT NULL CHECK (fence > 0),
    revoked boolean NOT NULL,
    CONSTRAINT uk_ingress_binding_tenant_id UNIQUE (tenant_id, id),
    -- Host ownership is permanent, including after revocation.
    CONSTRAINT uk_ingress_binding_host UNIQUE (tenant_id, environment, host)
);

CREATE TABLE public.ddc_tenant_ingress_snapshot_t0 (
    id bigint PRIMARY KEY CHECK (id > 0),
    tenant_id bigint NOT NULL CHECK (tenant_id > 0),
    create_user_id varchar(128) NOT NULL,
    create_time timestamptz NOT NULL,
    update_user_id varchar(128) NOT NULL,
    update_time timestamptz NOT NULL,
    deleted_at timestamp CHECK (deleted_at IS NULL),
    version bigint NOT NULL CHECK (version >= 0),
    binding_id bigint NOT NULL CHECK (binding_id > 0),
    revision bigint NOT NULL CHECK (revision > 0),
    fence bigint NOT NULL CHECK (fence > 0),
    digest varchar(64) NOT NULL CHECK (digest ~ '^[0-9a-f]{64}$'),
    material text NOT NULL CHECK (jsonb_typeof(material::jsonb) = 'object'),
    state varchar(8) NOT NULL CHECK (state IN ('PREPARED', 'SERVING', 'REVOKED')),
    CONSTRAINT fk_ingress_snapshot_binding FOREIGN KEY (tenant_id, binding_id)
        REFERENCES public.ddc_tenant_ingress_binding_t0 (tenant_id, id),
    CONSTRAINT uk_ingress_snapshot_revision UNIQUE (tenant_id, binding_id, revision),
    CONSTRAINT ck_ingress_snapshot_digest CHECK (encode(sha256(convert_to(material, 'UTF8')), 'hex') = digest)
);

CREATE FUNCTION public.ddc_tenant_ingress_binding_guard() RETURNS trigger
LANGUAGE plpgsql AS $binding$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'TENANT_INGRESS_BINDING_IMMUTABLE' USING ERRCODE = '23514';
    END IF;
    IF (NEW.id, NEW.tenant_id, NEW.environment, NEW.host, NEW.identity_tenant_id)
        IS DISTINCT FROM (OLD.id, OLD.tenant_id, OLD.environment, OLD.host, OLD.identity_tenant_id)
        OR NEW.fence < OLD.fence OR (NEW.revoked IS DISTINCT FROM OLD.revoked AND NEW.fence <= OLD.fence) THEN
        RAISE EXCEPTION 'TENANT_INGRESS_BINDING_IMMUTABLE' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$binding$;

CREATE FUNCTION public.ddc_tenant_ingress_snapshot_guard() RETURNS trigger
LANGUAGE plpgsql AS $snapshot$
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'TENANT_INGRESS_SNAPSHOT_IMMUTABLE' USING ERRCODE = '23514';
    END IF;
    IF (NEW.id, NEW.tenant_id, NEW.binding_id, NEW.revision, NEW.fence, NEW.digest, NEW.material)
        IS DISTINCT FROM (OLD.id, OLD.tenant_id, OLD.binding_id, OLD.revision, OLD.fence, OLD.digest, OLD.material)
        OR (OLD.state = 'REVOKED' AND NEW.state <> 'REVOKED')
        OR (OLD.state = 'SERVING' AND NEW.state = 'PREPARED') THEN
        RAISE EXCEPTION 'TENANT_INGRESS_SNAPSHOT_IMMUTABLE' USING ERRCODE = '23514';
    END IF;
    RETURN NEW;
END;
$snapshot$;

CREATE TRIGGER ddc_tenant_ingress_binding_immutable
BEFORE UPDATE OR DELETE ON public.ddc_tenant_ingress_binding_t0
FOR EACH ROW EXECUTE FUNCTION public.ddc_tenant_ingress_binding_guard();

CREATE TRIGGER ddc_tenant_ingress_snapshot_immutable
BEFORE UPDATE OR DELETE ON public.ddc_tenant_ingress_snapshot_t0
FOR EACH ROW EXECUTE FUNCTION public.ddc_tenant_ingress_snapshot_guard();
