create table site_content (
    id integer primary key check(id=1),
    title text not null default '',
    introduction text not null default '',
    presentation text not null default '',
    contact_email text not null default '',
    opening_hours text not null default '',
    updated_at timestamptz not null default now()
);
insert into site_content(id) values(1);
