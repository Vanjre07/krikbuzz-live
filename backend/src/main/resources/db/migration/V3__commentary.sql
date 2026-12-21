alter table balls add column commentary_status text not null default 'pending';
create index commentary_queue on balls(commentary_status,seq);
