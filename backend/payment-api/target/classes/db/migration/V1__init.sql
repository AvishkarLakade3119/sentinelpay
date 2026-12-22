create table app_user (
  username varchar(30) primary key,
  password_hash varchar(100) not null,
  created_at timestamptz not null
);
create table wallet (
  owner varchar(30) primary key references app_user(username),
  balance numeric(19,2) not null check (balance >= 0)
);
create table payment (
  id varchar(40) primary key,
  payer varchar(30) not null references wallet(owner),
  payee varchar(30) not null references wallet(owner),
  amount numeric(19,2) not null check (amount > 0),
  status varchar(20) not null,
  idempotency_key varchar(64) not null,
  device_id varchar(64) not null,
  ip varchar(64) not null,
  created_at timestamptz not null,
  unique (payer, idempotency_key)
);
create index payment_payer_time on payment (payer, created_at desc);
create table ledger_entry (
  id bigint generated always as identity primary key,
  transaction_id varchar(40) not null,
  account varchar(30) not null,
  delta numeric(19,2) not null,
  created_at timestamptz not null
);
