create table workspace_finding (
 id uuid primary key default gen_random_uuid(), workspace_id uuid not null references customer_workspace on delete cascade,
 kind text not null check(kind in ('INSIGHT','RISK')), rule text not null, anchor text not null,
 period_start date not null,period_end date not null, evidence jsonb not null, explanation text not null,
 severity text not null check(severity in ('INFO','WARNING','HIGH')), score integer check(score between 0 and 100),
 operation_id uuid references demo_operation on delete cascade, created_at timestamptz not null default now(),
 status text not null default 'NEW' check(status in ('NEW','REVIEWED','DISMISSED','CONFIRMED_BY_USER')),
 unique(workspace_id,kind,rule,anchor)
);
create index finding_feed on workspace_finding(workspace_id,kind,status,severity,created_at desc);
alter table audit_event add column resource_type text not null default 'WORKSPACE',
 add column resource_id uuid, add column outcome text not null default 'RECORDED',
 add column actor_kind text not null default 'WORKSPACE_USER';
create table assistant_quota(workspace_id uuid primary key references customer_workspace on delete cascade,
 minute timestamptz not null, requests integer not null);
create function record_safe_event(w uuid,action text,resource text,ref uuid,result text,actor text)
returns void language sql as $$
 insert into audit_event(id,workspace_id,operating_mode,event_type,occurred_at,resource_type,resource_id,outcome,actor_kind)
 select gen_random_uuid(),id,operating_mode,action,now(),resource,ref,result,actor from customer_workspace where id=w;
$$;
create function capture_demo_event() returns trigger language plpgsql as $$
declare w uuid; k text; r uuid; a text; result text:='RECORDED';
begin
 if tg_table_name='demo_operation_event' then
  select workspace_id,kind into w,k from demo_operation where id=new.operation_id;
  a:=k||'_'||new.status; r:=new.operation_id; result:=new.status;
 elsif tg_table_name='demo_card_event' then
  select workspace_id into w from demo_card where id=new.card_id;
  k:='CARD';a:='CARD_'||new.action;r:=new.card_id;
 elsif tg_table_name='workspace_finding' then
  w:=new.workspace_id;k:=new.kind;r:=new.id;
  if tg_op='UPDATE' and old.status=new.status then return new; end if;
  a:=k||'_'||new.status;
 else
  w:=new.workspace_id;k:='BANK_CONNECTION';r:=new.id;
  if tg_op='INSERT' then a:='BANK_CONNECTED';
  elsif new.last_synced_at is distinct from old.last_synced_at then a:='ACCOUNT_SYNC';
  elsif new.status is distinct from old.status then a:='CONNECTION_STATUS';
  else return new;end if;
 end if;
 perform record_safe_event(w,a,k,r,result,case when tg_table_name='workspace_finding' and tg_op='INSERT' then 'RULE_ENGINE' else 'WORKSPACE_USER' end);
 return new;
end $$;
create trigger audit_operations after insert on demo_operation_event for each row execute function capture_demo_event();
create trigger audit_cards after insert on demo_card_event for each row execute function capture_demo_event();
create trigger audit_connections after insert or update on bank_connection for each row execute function capture_demo_event();
create trigger audit_findings after insert or update on workspace_finding for each row execute function capture_demo_event();

create view assistant_postings as
 select t.workspace_id,t.id,t.amount,t.direction,t.transaction_date,
 coalesce(o.category_code,t.category_code,'UNCATEGORIZED') as category
 from reportable_bank_transaction t join connected_account a on a.id=t.account_id and a.workspace_id=t.workspace_id
 join bank_connection c on c.id=a.connection_id and c.workspace_id=t.workspace_id
 left join transaction_category_override o on o.workspace_id=t.workspace_id and o.transaction_id=t.id
 where c.status='ACTIVE' and not t.pending and t.currency='INR' and coalesce(o.category_code,t.category_code,'UNCATEGORIZED')<>'TRANSFER';create unique index audit_session_once on audit_event(workspace_id,event_type,correlation_id) where resource_type='SESSION' and correlation_id is not null;
