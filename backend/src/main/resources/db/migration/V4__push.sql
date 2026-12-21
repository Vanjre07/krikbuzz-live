alter table push_subscriptions add column user_id bigint references users(id);
create table push_cursor(id int primary key,seq bigint not null);
insert into push_cursor values(1,0);