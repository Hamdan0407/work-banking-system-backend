alter table customer_workspace alter column identity_issuer drop default;
alter table customer_workspace add constraint workspace_display_name_nonblank check (length(trim(display_name)) between 1 and 100);
alter table customer_workspace add constraint workspace_onboarding_valid check (onboarding_status in ('NEW', 'COMPLETE'));
