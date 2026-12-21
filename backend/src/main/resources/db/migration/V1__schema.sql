create table users(id bigserial primary key,email varchar(254) unique not null,name varchar(50) not null,password text not null,role text not null check(role in ('ADMIN','FAN')));
create table teams(name text primary key);
insert into teams values ('India'),('Australia');
create table players(name text primary key, team text references teams, position int, role text,unique(team,position));
insert into players values
('Rohit Sharma','India',0,'Batter'),
('Shubman Gill','India',1,'Batter'),
('Virat Kohli','India',2,'Batter'),
('Suryakumar Yadav','India',3,'Batter'),
('Rishabh Pant','India',4,'Keeper'),
('Hardik Pandya','India',5,'All-rounder'),
('Ravindra Jadeja','India',6,'All-rounder'),
('Axar Patel','India',7,'All-rounder'),
('Kuldeep Yadav','India',8,'Bowler'),
('Jasprit Bumrah','India',9,'Bowler'),
('Arshdeep Singh','India',10,'Bowler'),
('Travis Head','Australia',0,'Batter'),
('David Warner','Australia',1,'Batter'),
('Mitchell Marsh','Australia',2,'Batter'),
('Glenn Maxwell','Australia',3,'Batter'),
('Josh Inglis','Australia',4,'Keeper'),
('Marcus Stoinis','Australia',5,'All-rounder'),
('Tim David','Australia',6,'All-rounder'),
('Pat Cummins','Australia',7,'All-rounder'),
('Mitchell Starc','Australia',8,'Bowler'),
('Adam Zampa','Australia',9,'Bowler'),
('Josh Hazlewood','Australia',10,'Bowler');
create table matches(id text primary key,home text references teams,away text references teams,seq bigint default 0,state text,next_tick timestamptz default now());
insert into matches(id,home,away) values('demo','India','Australia');
create table match_cycles(match_id text references matches,cycle bigint,result text,primary key(match_id,cycle));
create table innings(match_id text,cycle bigint,number int,team text references teams,runs int check(runs>=0),wickets int check(wickets between 0 and 10),legal int check(legal between 0 and 120),primary key(match_id,cycle,number),foreign key(match_id,cycle) references match_cycles);
create table balls(match_id text,seq bigint,cycle bigint,innings int,over_number int,ball_number int,striker text references players,partner text references players,bowler text references players,batter_runs int check(batter_runs>=0),extras int check(extras>=0),legal boolean,wicket boolean,payload text not null,commentary text,created_at timestamptz default now(),primary key(match_id,seq),foreign key(match_id,cycle,innings) references innings);
create index over_idx on balls(match_id,cycle,innings,over_number);
create index batter_idx on balls(striker,cycle);
create index bowler_idx on balls(bowler,cycle);
create table predictions(user_id bigint references users,match_id text,match_cycle bigint,innings int,over_number int,bucket text check(bucket in ('0-5','6-10','11+')),points int check(points in (0,3,10)),actual int,voided boolean default false,primary key(user_id,match_id,match_cycle,innings,over_number),foreign key(match_id,match_cycle) references match_cycles);
create index settlement on predictions(match_id,match_cycle,innings,over_number,user_id);
create table chat_messages(id bigserial primary key,match_id text references matches,user_id bigint references users,body varchar(300),created_at timestamptz default now());
create index recent on chat_messages(match_id,id);
create table innings_summaries(match_id text,cycle bigint,innings int,payload text,primary key(match_id,cycle,innings),foreign key(match_id,cycle,innings) references innings);
create table push_subscriptions(endpoint text primary key,p256dh text,auth text);

