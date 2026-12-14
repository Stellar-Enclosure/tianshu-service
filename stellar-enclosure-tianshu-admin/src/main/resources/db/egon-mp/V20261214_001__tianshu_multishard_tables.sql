-- Multi-shard expansion (_t0.._t7) and EgonModel org_id / dept_id technical columns for Tianshu.
DO $$
DECLARE
    egon_tbl text;
    sharded_tbl text;
    idx int;
    src_table text;
    dst_table text;
BEGIN
    FOREACH egon_tbl IN ARRAY ARRAY[
        'ddc_config_boot_binding_t0',
        'ddc_biz_t0', 'ddc_env_t0', 'ddc_app_t0', 'ddc_namespace_t0', 'ddc_namespace_env_app_t0',
        'ddc_config_item_t0', 'ddc_config_version_t0', 'ddc_config_process_receipt_t0',
        'ddc_config_workload_observation_t0', 'ddc_service_observation_t0',
        'ddc_tenant_ingress_binding_t0', 'ddc_tenant_ingress_snapshot_t0',
        'ddc_tenant_ingress_intent_t0', 'ddc_tenant_ingress_desired_t0', 'ddc_tenant_ingress_step_t0',
        'ddc_publish_task_t0', 'ddc_publish_ack_t0', 'ddc_instance_t0', 'ddc_operation_log_t0',
        'ddc_ai_resource_t0', 'ddc_i18n_page_t0', 'ddc_metadata_scope_t0', 'ddc_source_import_grant_t0',
        'ddc_i18n_source_version_t0', 'ddc_resource_metadata_projection_t0', 'ddc_i18n_source_message_t0',
        'ddc_i18n_import_receipt_t0', 'ddc_catalog_activation_projection_t0', 'ddc_catalog_activation_producer_t0',
        'ddc_i18n_published_override_t0', 'ddc_ai_version_t0', 'ddc_ai_draft_node_t0',
        'ddc_ai_version_node_t0', 'ddc_ai_publication_t0', 'ddc_ai_usage_feedback_t0',
        'ddc_ai_optimization_policy_t0', 'ddc_ai_optimization_run_t0',
        'ddc_si_resource_t0', 'ddc_si_version_t0', 'ddc_si_binding_t0',
        'ddc_si_reference_t0', 'ddc_si_embedding_chunk_t0'
    ]
    LOOP
        IF to_regclass('public.' || egon_tbl) IS NOT NULL THEN
            EXECUTE format(
                'ALTER TABLE public.%I ADD COLUMN IF NOT EXISTS org_id BIGINT NOT NULL DEFAULT 0, ADD COLUMN IF NOT EXISTS dept_id BIGINT NOT NULL DEFAULT 0',
                egon_tbl
            );
        END IF;
    END LOOP;

    FOREACH sharded_tbl IN ARRAY ARRAY[
        'ddc_biz', 'ddc_env', 'ddc_app', 'ddc_namespace', 'ddc_namespace_env_app',
        'ddc_config_item', 'ddc_config_version', 'ddc_config_process_receipt',
        'ddc_config_workload_observation', 'ddc_service_observation',
        'ddc_tenant_ingress_binding', 'ddc_tenant_ingress_snapshot',
        'ddc_tenant_ingress_intent', 'ddc_tenant_ingress_desired', 'ddc_tenant_ingress_step',
        'ddc_publish_task', 'ddc_publish_ack', 'ddc_instance', 'ddc_operation_log',
        'ddc_ai_resource', 'ddc_i18n_page', 'ddc_metadata_scope', 'ddc_source_import_grant',
        'ddc_i18n_source_version', 'ddc_resource_metadata_projection', 'ddc_i18n_source_message',
        'ddc_i18n_import_receipt', 'ddc_catalog_activation_projection', 'ddc_catalog_activation_producer',
        'ddc_i18n_published_override', 'ddc_list_definition', 'ddc_list_template',
        'ddc_list_template_column', 'ddc_list_selection', 'ddc_ai_version', 'ddc_ai_draft_node',
        'ddc_ai_version_node', 'ddc_ai_publication', 'ddc_ai_usage_feedback',
        'ddc_ai_optimization_policy', 'ddc_ai_optimization_run',
        'ddc_si_resource', 'ddc_si_version', 'ddc_si_binding',
        'ddc_si_reference', 'ddc_si_embedding_chunk', 'ddc_metadata_bootstrap_receipt'
    ]
    LOOP
        src_table := sharded_tbl || '_t0';
        IF to_regclass('public.' || src_table) IS NOT NULL THEN
            FOR idx IN 1..7 LOOP
                dst_table := sharded_tbl || '_t' || idx;
                IF to_regclass('public.' || dst_table) IS NULL THEN
                    EXECUTE format(
                        'CREATE TABLE public.%I (LIKE public.%I INCLUDING DEFAULTS INCLUDING CONSTRAINTS INCLUDING INDEXES)',
                        dst_table,
                        src_table
                    );
                END IF;
            END LOOP;
        END IF;
    END LOOP;
END $$;
