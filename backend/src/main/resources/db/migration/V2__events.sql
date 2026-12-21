create table match_events(id bigserial primary key,payload text not null);
create table rate_attempts(scope text not null, identity text not null, created_at timestamptz not null default now());
create index rate_attempts_idx on rate_attempts(scope,identity,created_at);
