alter table balls add column commentary_attempts int not null default 0;
alter table balls add column commentary_claimed_at timestamptz;
alter table innings_summaries add column ai_status text not null default 'pending';
alter table innings_summaries add column ai_claimed_at timestamptz;