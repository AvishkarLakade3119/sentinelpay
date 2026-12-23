create table outbox_event (
  id varchar(36) primary key,
  payload text not null,
  created_at timestamptz not null default now(),
  published_at timestamptz
);
