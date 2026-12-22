alter table app_user add column role varchar(20) not null default 'CUSTOMER';
create table audit_event (
  id bigint generated always as identity primary key,
  payment_id varchar(40) not null references payment(id),
  analyst varchar(30) not null references app_user(username),
  decision varchar(10) not null,
  result varchar(20) not null,
  reason varchar(200) not null,
  created_at timestamptz not null
);
