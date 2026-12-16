-- 仅 API 隔离测试用，不是 MySQL 迁移入口。
create table travel_user (
 id bigint auto_increment primary key, username varchar_ignorecase(64) unique, password_hash varchar(255),
 nickname varchar(64), avatar blob null, status tinyint default 0, is_delete tinyint default 0, session_epoch bigint default 0,
 memory_enabled tinyint default 0, active_chat varchar(36), workspace_version bigint default 0,
 update_actor_type tinyint, create_by bigint, update_by bigint
);
create table travel_user_session(token_hash char(64) primary key, user_id bigint, session_epoch bigint, expires_at timestamp);
create table travel_preference(id bigint auto_increment primary key,user_id bigint,category varchar, preference_key varchar,
 content varchar,create_by bigint,update_by bigint,is_delete tinyint default 0);
create table travel_trip(id bigint auto_increment primary key,user_id bigint, public_id varchar, name varchar,
 destination_name varchar,start_date date,end_date date, traveler_count int, day_count int,budget_amount decimal(12,2),
 budget_basis tinyint,trip_constraints varchar,revision int,create_by bigint,update_by bigint,is_delete tinyint default 0, unique(user_id, public_id));
create table travel_trip_cost(id bigint auto_increment primary key,trip_id bigint,category tinyint,item_name varchar,cost_basis tinyint,
 unit_price int,billing_unit tinyint,quantity int,period_count int,create_by bigint,update_by bigint);
create table travel_trip_activity(id bigint auto_increment primary key,trip_id bigint,day_no int,activity_date date,time_slot tinyint,
 sort_no int,start_time time,end_time time,activity_name varchar,reason varchar,notes varchar,create_by bigint,update_by bigint);
create table travel_conversation(id bigint auto_increment primary key,user_id bigint,public_id varchar,title varchar,current_trip_id bigint,
 context_json varchar,is_delete tinyint default 0,update_at timestamp default current_timestamp, create_by bigint,update_by bigint,unique(user_id,public_id));
create table travel_message(id bigint auto_increment primary key,conversation_id bigint,speaker int,content varchar,message_state int,faq_result tinyint,
 reply_to_id bigint,trip_id bigint,result_json varchar,base_revision int,proposal_state tinyint,proposal_json varchar,create_by bigint,update_by bigint);
create table travel_faq(id bigint primary key,question varchar,answer varchar,status int,is_delete int,index_state int);
create table travel_faq_variant(id bigint primary key,faq_id bigint,question varchar);
insert into travel_faq values(1,'需要提前预约吗？','建议先看官方预约公告。',0,0,2);
insert into travel_faq_variant values(1,1,'要不要预约？');
