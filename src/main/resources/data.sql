-- ddl-auto: update 로 데이터가 재기동 후에도 남으므로, 여러 번 실행해도 중복 오류가 나지 않도록 MERGE 로 넣는다.
merge into users u
using (select 1 as id from dual) s
on (u.id = s.id)
when not matched then
    insert (ID, USER_NAME, CREATED_AT, MODIFIED_AT)
    values (1, '홍길동', sysdate, sysdate);

merge into folder f
using (select 1 as id from dual) s
on (f.id = s.id)
when not matched then
    insert (ID, USER_ID, FOLDER_NAME, CREATED_AT, MODIFIED_AT)
    values (1, 1, '내폴더', sysdate, sysdate);
