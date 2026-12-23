create table alert (
  event_id varchar(36) primary key,
  payment_id varchar(40) not null,
  payer varchar(30) not null,
  status varchar(20) not null,
  created_at timestamptz not null default now()
);
