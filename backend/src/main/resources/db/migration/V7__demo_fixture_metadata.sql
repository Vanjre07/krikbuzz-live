-- Explicit demo fixture assignments. These describe the simulated roster,
-- rather than claiming current real-world national-team appointments.
alter table teams add column captain text references players(name);
alter table teams add column vice_captain text references players(name);
alter table teams add column coach text;
alter table teams add column wicketkeeper text references players(name);

update teams set captain='Rohit Sharma', vice_captain='Hardik Pandya',
    coach='Rahul Dravid', wicketkeeper='Rishabh Pant' where name='India';
update teams set captain='Mitchell Marsh', vice_captain='Pat Cummins',
    coach='Andrew McDonald', wicketkeeper='Josh Inglis' where name='Australia';

alter table matches add column venue text not null default 'M. Chinnaswamy Stadium, Bengaluru';
alter table matches add column series text not null default 'Krikbuzz Live T20 Demo Series';
alter table matches add column format text not null default 'T20';
alter table matches add column overs_per_innings int not null default 20 check (overs_per_innings > 0);

alter table match_cycles add column toss_winner text references teams(name);
alter table match_cycles add column toss_decision text check (toss_decision in ('BAT','BOWL'));
alter table match_cycles add column started_at timestamptz not null default now();

-- The engine always puts India in to bat first. Alternate the demo toss
-- outcome per cycle while retaining that actual batting order.
update match_cycles set
    toss_winner=case when cycle % 2 = 1 then 'India' else 'Australia' end,
    toss_decision=case when cycle % 2 = 1 then 'BAT' else 'BOWL' end,
    started_at=coalesce((select min(b.created_at) from balls b
       where b.match_id=match_cycles.match_id and b.cycle=match_cycles.cycle), started_at)
where match_id='demo';
