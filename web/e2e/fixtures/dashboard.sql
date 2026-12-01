-- Load once into a disposable test database after migration V4.
BEGIN;
INSERT INTO member(id,username,password_hash,display_name,email,zone) VALUES
('77000000-0000-4000-8000-000000000001','dashboard_fixture','$2b$12$m8BUJN0l69YdWkDbBzdw/e3s0kzD1psMe5roRem04biUch3wxy5Fe','Dashboard Fixture','dashboard@example.test','Asia/Kolkata');
INSERT INTO platform_link(id,owner,platform,handle,sync_failed) VALUES
('77000000-0000-4000-8000-000000000002','77000000-0000-4000-8000-000000000001','codeforces','cf_fixture',true),
('77000000-0000-4000-8000-000000000003','77000000-0000-4000-8000-000000000001','leetcode','lc_fixture',false);
INSERT INTO platform_problem VALUES ('codeforces','fixture-pair','Pair Sum','900'),('leetcode','fixture-grid','Grid Walk','Easy');
INSERT INTO problem_topic VALUES ('codeforces','fixture-pair','Arrays'),('codeforces','fixture-pair','Hash Tables');
INSERT INTO user_solve SELECT owner,platform,'fixture-pair','2026-01-02 20:00Z',null FROM platform_link WHERE handle='cf_fixture' AND id='77000000-0000-4000-8000-000000000002';
INSERT INTO user_solve SELECT owner,platform,'fixture-grid',null,'2026-01-01' FROM platform_link WHERE id='77000000-0000-4000-8000-000000000003';
INSERT INTO submission SELECT owner,id,platform,'fixture-pair',n::text,'JavaScript',timestamptz '2026-01-02 20:00Z'+n*interval '1 minute',null,true,false
FROM platform_link CROSS JOIN generate_series(1,2) n WHERE id='77000000-0000-4000-8000-000000000002';
INSERT INTO submission SELECT owner,id,platform,'fixture-grid',n::text,'Python',null,date '2026-01-01',false,true
FROM platform_link CROSS JOIN generate_series(1,19) n WHERE id='77000000-0000-4000-8000-000000000003';
INSERT INTO platform_snapshot VALUES ('77000000-0000-4000-8000-000000000002','2026-01-03 01:00Z','Fixture provider','Partial sample of recent solo submissions',1350,null);
INSERT INTO platform_snapshot VALUES ('77000000-0000-4000-8000-000000000003',now(),'Fixture provider','Controlled four-problem catalog',null,null,1,4);
COMMIT;
