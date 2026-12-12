// Disposable PostgreSQL-compatible verification; never connects to live data.
import {readFileSync,readdirSync} from 'node:fs';
import {resolve,join,dirname} from 'node:path';
import {pathToFileURL,fileURLToPath} from 'node:url';
import assert from 'node:assert/strict';
const {PGlite}=await import(pathToFileURL(resolve(process.argv[2],'node_modules/@electric-sql/pglite/dist/index.js')).href);
const db=new PGlite(),directory=join(dirname(fileURLToPath(import.meta.url)),'../backend/src/main/resources/db/migration');
try{
 for(const f of readdirSync(directory).filter(f=>/^V\d+__.*\.sql$/.test(f)).sort((a,b)=>Number(a.match(/^V(\d+)/)[1])-Number(b.match(/^V(\d+)/)[1]))){
  if(f.startsWith('V22__'))await db.exec("INSERT INTO users(username,password_hash,role) VALUES('legacy-domain-a','hash','ROLE_DOMAIN_ADMIN'),('legacy-domain-b','hash','ROLE_DOMAIN_ADMIN'); INSERT INTO edu_domain_admins(user_id,domain,active,assigned_at) SELECT id,CASE WHEN username='legacy-domain-a' THEN 'ROLE_CASE_PROCESSOR' ELSE 'ROLE_MEDICAL_REVIEWER' END,TRUE,CURRENT_TIMESTAMP FROM users WHERE username IN ('legacy-domain-a','legacy-domain-b') ORDER BY id");
  if(f.startsWith('V24__'))await db.exec("INSERT INTO users(username,password_hash,role) VALUES('legacy-student','hash','ROLE_STUDENT'); INSERT INTO edu_colleges(code,name,active,created_at) VALUES('LEGACY','Legacy College',TRUE,CURRENT_TIMESTAMP); INSERT INTO edu_student_id_reservations(college_id,token_hash,expires_at) SELECT id,repeat('f',64),CURRENT_TIMESTAMP+INTERVAL '1 hour' FROM edu_colleges WHERE code='LEGACY'; BEGIN; INSERT INTO edu_students(user_id,college_id,reservation_id,student_code,created_at) SELECT u.id,r.college_id,r.id,r.student_code,CURRENT_TIMESTAMP FROM users u CROSS JOIN edu_student_id_reservations r WHERE u.username='legacy-student' AND r.token_hash=repeat('f',64); INSERT INTO edu_student_domains(student_id,domain,status,requested_at) SELECT s.id,d.domain,'PENDING',CURRENT_TIMESTAMP FROM edu_students s CROSS JOIN (SELECT DISTINCT domain FROM edu_domain_stages)d; COMMIT;");
  if(f.startsWith('V25__'))await db.exec("INSERT INTO users(username,password_hash,role) VALUES('legacy-report-admin','hash','ROLE_ADMIN');INSERT INTO edu_progress_reports(generated_by,domain,snapshot_json,pdf_bytes,sha256,file_name,created_at) SELECT id,'ROLE_AUDITOR','{\"legacy\":true}'::jsonb,decode('255044462d6c6567616379','hex'),repeat('f',64),'legacy-progress.pdf',CURRENT_TIMESTAMP FROM users WHERE username='legacy-report-admin'");
  await db.exec(readFileSync(join(directory,f),'utf8'));
  if(f.startsWith('V25__')){const legacy=(await db.query("SELECT encode(r.pdf_bytes,'hex') pdf,r.sha256,r.snapshot_json snapshot,d.domain FROM edu_progress_reports r JOIN edu_report_domains d ON d.report_id=r.id WHERE r.file_name='legacy-progress.pdf'")).rows[0];assert.equal(legacy.pdf,'255044462d6c6567616379');assert.equal(legacy.sha256,'f'.repeat(64));assert.equal(legacy.domain,'ROLE_AUDITOR');assert.deepEqual(legacy.snapshot,{legacy:true});}

  if(f.startsWith('V24__'))assert.match((await db.query("SELECT student_code FROM edu_students s JOIN users u ON u.id=s.user_id WHERE u.username='legacy-student'")).rows[0].student_code,/^ST-[0-9]+$/);
  if(f.startsWith('V22__')){
   const migrated=(await db.query('SELECT a.domain,a.active,u.username FROM edu_domain_admins a JOIN users u ON u.id=a.user_id ORDER BY a.id')).rows;
   assert.equal(migrated.length,2);assert.equal(migrated[0].active,true);assert.equal(migrated[1].active,false);assert.ok(migrated.every(g=>g.domain===null));
   await assert.rejects(db.exec('UPDATE edu_domain_admins SET active=TRUE WHERE active=FALSE'),e=>e.code==='23505');
   await db.exec('UPDATE edu_domain_admins SET active=FALSE');
  }
 }
 await db.exec("INSERT INTO users(username,password_hash,role) VALUES('edu-root','hash','ROLE_ADMIN'),('edu-alpha','hash','ROLE_COLLEGE_ADMIN'),('edu-beta','hash','ROLE_COLLEGE_ADMIN'),('edu-domain','hash','ROLE_DOMAIN_ADMIN'),('edu-student','hash','ROLE_STUDENT'),('edu-other','hash','ROLE_STUDENT'),('edu-clinical','hash','ROLE_CASE_PROCESSOR')");
 const uid=async n=>(await db.query('SELECT id FROM users WHERE username=$1',[n])).rows[0].id;
 await db.exec("INSERT INTO edu_colleges(code,name,active,created_at) VALUES('SYN-A','Synthetic Alpha',TRUE,CURRENT_TIMESTAMP),('SYN-B','Synthetic Beta',TRUE,CURRENT_TIMESTAMP)");
 const ca=(await db.query("SELECT id FROM edu_colleges WHERE code='SYN-A'")).rows[0].id,cb=(await db.query("SELECT id FROM edu_colleges WHERE code='SYN-B'")).rows[0].id;
 await db.exec(`INSERT INTO edu_college_admins(user_id,college_id,active,assigned_at) VALUES(${await uid('edu-alpha')},${ca},TRUE,CURRENT_TIMESTAMP),(${await uid('edu-beta')},${cb},TRUE,CURRENT_TIMESTAMP)`);
 await assert.rejects(db.exec(`INSERT INTO edu_college_admins(user_id,college_id,active,assigned_at) VALUES(${await uid('edu-root')},${ca},TRUE,CURRENT_TIMESTAMP)`),e=>e.code==='23514');
 await db.exec(`INSERT INTO edu_domain_admins(user_id,domain,active,assigned_at) VALUES(${await uid('edu-domain')},NULL,TRUE,CURRENT_TIMESTAMP)`);
 await assert.rejects(db.exec(`INSERT INTO edu_domain_admins(user_id,domain,active,assigned_at) VALUES(${await uid('legacy-domain-b')},NULL,TRUE,CURRENT_TIMESTAMP)`),e=>e.code==='23505');
 await db.exec(`INSERT INTO edu_student_id_reservations(college_id,token_hash,expires_at) VALUES(${ca},repeat('a',64),CURRENT_TIMESTAMP+INTERVAL '1 hour'),(${cb},repeat('b',64),CURRENT_TIMESTAMP+INTERVAL '1 hour')`);
 await db.exec("UPDATE edu_student_id_reservations r SET student_code=c.code||'-'||lpad(r.id::text,4,'0') FROM edu_colleges c WHERE c.id=r.college_id AND r.student_code IS NULL");
 const reservations=(await db.query("SELECT id,college_id,student_code FROM edu_student_id_reservations WHERE token_hash IN (repeat('a',64),repeat('b',64)) ORDER BY id")).rows;
 const student=(u,r,c)=>`INSERT INTO edu_students(user_id,college_id,reservation_id,student_code,created_at) VALUES(${u},${c},${r.id},'${r.student_code}',CURRENT_TIMESTAMP)`;
 await assert.rejects(db.exec(student(await uid('edu-clinical'),reservations[0],ca)),e=>e.code==='23514');
 await assert.rejects(db.exec(student(await uid('edu-student'),reservations[0],cb)),e=>e.code==='23514'||e.code==='23503');
 await db.exec('BEGIN;'+student(await uid('edu-student'),reservations[0],ca)+';'+student(await uid('edu-other'),reservations[1],cb)+";INSERT INTO edu_student_domains(student_id,domain,status,requested_at) SELECT s.id,d.domain,'PENDING',CURRENT_TIMESTAMP FROM edu_students s CROSS JOIN (SELECT DISTINCT domain FROM edu_domain_stages)d WHERE NOT EXISTS(SELECT 1 FROM edu_student_domains m WHERE m.student_id=s.id AND m.domain=d.domain);COMMIT;");
 const studentId=(await db.query(`SELECT id FROM edu_students WHERE college_id=${ca}`)).rows[0].id,otherId=(await db.query(`SELECT id FROM edu_students WHERE college_id=${cb}`)).rows[0].id;
 // V28: optional career records preserve existing identities and enforce one owner/revision.
 await assert.rejects(db.exec(`INSERT INTO edu_student_career_profiles(student_id,revision,updated_at) VALUES(99999999,1,CURRENT_TIMESTAMP)`),e=>e.code==='23503');
 await assert.rejects(db.exec(`INSERT INTO edu_student_career_profiles(student_id,revision,updated_at) VALUES(${studentId},0,CURRENT_TIMESTAMP)`),e=>e.code==='23514');
 await assert.rejects(db.exec(`INSERT INTO edu_student_career_profiles(student_id,revision,updated_at,qualification) VALUES(${studentId},1,CURRENT_TIMESTAMP,'UNSUPPORTED')`),e=>e.code==='23514');
 await db.exec(`INSERT INTO edu_student_career_profiles(student_id,revision,updated_at,qualification,city) VALUES(${studentId},1,CURRENT_TIMESTAMP,'B_PHARM','Synthetic Pune')`);
 await assert.rejects(db.exec(`INSERT INTO edu_student_career_profiles(student_id,revision,updated_at) VALUES(${studentId},1,CURRENT_TIMESTAMP)`),e=>e.code==='23505');
 assert.equal((await db.query(`SELECT city FROM edu_student_career_profiles WHERE student_id=${studentId}`)).rows[0].city,'Synthetic Pune');
 console.log('PASS V28 additive student career profiles: owner foreign key, unique profile, supported education values and positive revisions');
 await assert.rejects(db.exec(`UPDATE edu_students SET college_id=${cb} WHERE id=${studentId}`),e=>e.code==='23514');

 await assert.rejects(db.exec(`UPDATE edu_student_domains SET status='APPROVED',reviewer_id=${await uid('edu-beta')},reason='Wrong college',reviewed_at=CURRENT_TIMESTAMP WHERE student_id=${studentId}`),e=>e.code==='23514');
 await assert.rejects(db.exec(`UPDATE edu_student_domains SET status='APPROVED',reviewer_id=${await uid('edu-clinical')},reason='Clinical user cannot approve',reviewed_at=CURRENT_TIMESTAMP WHERE student_id=${studentId}`),e=>e.code==='23514');
 await assert.rejects(db.exec(`UPDATE edu_student_domains SET status='APPROVED',reviewer_id=${await uid('edu-domain')},reason='Domain cannot grant college access',reviewed_at=CURRENT_TIMESTAMP WHERE student_id=${studentId}`),e=>e.code==='23514');
 await db.exec(`INSERT INTO edu_college_student_sequences(college_id,last_value) VALUES(${ca},1)`);
 await assert.rejects(db.exec(`UPDATE edu_college_student_sequences SET last_value=0 WHERE college_id=${ca}`),e=>e.code==='23514');
 await assert.rejects(db.exec(`DELETE FROM edu_college_student_sequences WHERE college_id=${ca}`),e=>e.code==='23514');
 const task=(student=studentId,college=ca,actor,stage='Case intake')=>`INSERT INTO edu_tasks(college_id,student_id,assigned_by,domain,stage,title,description,instructions,due_at,status,progress,created_at,updated_at) VALUES(${college},${student},${actor},'ROLE_CASE_PROCESSOR','${stage}','Synthetic assignment','Source review exercise','Verify source evidence',CURRENT_TIMESTAMP+INTERVAL '1 day','NOT_STARTED',0,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)`;
 await assert.rejects(db.exec(task(studentId,ca,await uid('edu-alpha'))),e=>e.code==='23514');
 await db.exec(`UPDATE edu_student_domains SET status='APPROVED',reviewer_id=${await uid('edu-root')},reason='Enrollment verified',reviewed_at=CURRENT_TIMESTAMP`);
 await assert.rejects(db.exec(task(studentId,cb,await uid('edu-beta'))),e=>e.code==='23514'||e.code==='23503');
 await assert.rejects(db.exec(task(studentId,ca,await uid('edu-beta'))),e=>e.code==='23514');
 await assert.rejects(db.exec(task(studentId,ca,await uid('edu-alpha'),'Causality assessment')),e=>e.code==='23503');
 await db.exec(task(studentId,ca,await uid('edu-alpha')));const tid=(await db.query('SELECT id FROM edu_tasks')).rows[0].id;
 await assert.rejects(db.exec(`UPDATE edu_tasks SET student_id=${otherId},college_id=${cb} WHERE id=${tid}`),e=>e.code==='23514');
 const submission=(student=studentId,version=0)=>`INSERT INTO edu_task_submissions(task_id,student_id,source_task_version,status,progress,work_done,pending_work,remaining_work,evidence_json,created_at) VALUES(${tid},${student},${version},'SUBMITTED',100,'Synthetic source reviewed','','','{}'::jsonb,CURRENT_TIMESTAMP)`;
 await assert.rejects(db.exec(submission(otherId)),e=>e.code==='23514'||e.code==='23503');await assert.rejects(db.exec(submission(studentId,1)),e=>e.code==='23514');await db.exec(submission());await assert.rejects(db.exec(submission()),e=>e.code==='23505');
 const sid=(await db.query('SELECT id FROM edu_task_submissions')).rows[0].id;
 await db.exec(`UPDATE edu_tasks SET status='SUBMITTED',progress=100,row_version=1 WHERE id=${tid}`);
 const feedback=actor=>`INSERT INTO edu_task_feedback(task_id,submission_id,reviewer_id,outcome,feedback,created_at) VALUES(${tid},${sid},${actor},'COMPLETED','Synthetic evidence accepted',CURRENT_TIMESTAMP)`;
 await assert.rejects(db.exec(feedback(await uid('edu-beta'))),e=>e.code==='23514');await db.exec(feedback(await uid('edu-alpha')));
 await db.exec(`INSERT INTO edu_submission_documents(submission_id,file_name,file_bytes,sha256,created_at) VALUES(${sid},'source.pdf',decode('255044462d','hex'),repeat('a',64),CURRENT_TIMESTAMP)`);
 const report=(actor,college=ca,student=studentId)=>`INSERT INTO edu_progress_reports(generated_by,college_id,student_id,domain,snapshot_json,pdf_bytes,sha256,file_name,created_at) VALUES(${actor},${college},${student},'ROLE_CASE_PROCESSOR','{}'::jsonb,decode('255044462d','hex'),repeat('b',64),'progress.pdf',CURRENT_TIMESTAMP)`;
 await assert.rejects(db.exec(report(await uid('edu-beta'))),e=>e.code==='23514');await assert.rejects(db.exec(report(await uid('edu-other'))),e=>e.code==='23514');const createReport=async sql=>db.exec('BEGIN;'+sql+";INSERT INTO edu_report_domains(report_id,domain) SELECT id,domain FROM edu_progress_reports WHERE NOT EXISTS(SELECT 1 FROM edu_report_domains d WHERE d.report_id=edu_progress_reports.id);COMMIT;");await createReport(report(await uid('edu-student')));await createReport(report(await uid('edu-domain')).replace("'ROLE_CASE_PROCESSOR'","'ROLE_MEDICAL_REVIEWER'"));
 await assert.rejects(db.exec(`DELETE FROM edu_student_domains WHERE student_id=${studentId} AND domain='ROLE_MEDICAL_REVIEWER'`),e=>e.code==='23514');
 await db.exec("INSERT INTO users(username,password_hash,role) VALUES('partial-student','hash','ROLE_STUDENT');INSERT INTO edu_student_id_reservations(college_id,token_hash,expires_at) VALUES("+ca+",repeat('c',64),CURRENT_TIMESTAMP+INTERVAL '1 hour')");
 await db.exec("UPDATE edu_student_id_reservations r SET student_code=c.code||'-'||lpad(r.id::text,4,'0') FROM edu_colleges c WHERE c.id=r.college_id AND r.student_code IS NULL");
 const partial=(await db.query("SELECT id,student_code FROM edu_student_id_reservations WHERE token_hash=repeat('c',64)")).rows[0];
 await assert.rejects(db.exec(student(await uid('partial-student'),partial,ca)),e=>e.code==='23514');
 const order=actor=>`INSERT INTO edu_work_orders(college_id,created_by,domain,stage,title,description,instructions,due_at,created_at) VALUES(${ca},${actor},'ROLE_CASE_PROCESSOR','Case intake','Synthetic assignment','Source review exercise','Verify source evidence',CURRENT_TIMESTAMP+INTERVAL '2 days',CURRENT_TIMESTAMP)`;
 await assert.rejects(db.exec(order(await uid('edu-alpha'))),e=>e.code==='23514');await db.exec(order(await uid('edu-domain')));
 const oid=(await db.query('SELECT id FROM edu_work_orders')).rows[0].id;
 const linked=task(studentId,ca,await uid('edu-alpha')).replace('college_id,student_id,assigned_by','source_order_id,college_id,student_id,assigned_by').replace('VALUES(',`VALUES(${oid},`);
 await db.exec(linked);
 await assert.rejects(db.exec(`UPDATE edu_work_orders SET instructions='Changed instructions',last_changed_by=${await uid('edu-domain')} WHERE id=${oid}`),e=>e.code==='23514');
 await db.exec(`INSERT INTO edu_management_changes(actor_id,record_kind,record_id,before_json,after_json,reason,created_at) VALUES(${await uid('edu-domain')},'TASK',${tid},'{}','{}','Verified change',CURRENT_TIMESTAMP)`);
 await db.exec(report(await uid('edu-root')).replace("progress.pdf","legacy-client-progress.pdf"));
 assert.equal((await db.query("SELECT d.domain FROM edu_report_domains d JOIN edu_progress_reports r ON r.id=d.report_id WHERE r.file_name='legacy-client-progress.pdf'")).rows[0].domain,'ROLE_CASE_PROCESSOR');
 const existingReport=(await db.query("SELECT id FROM edu_progress_reports WHERE file_name='progress.pdf' ORDER BY id LIMIT 1")).rows[0].id;
 await assert.rejects(db.exec(`INSERT INTO edu_report_domains(report_id,domain) VALUES(${existingReport},'ROLE_PV_ANALYST')`),e=>e.code==='23514');
 for(const sql of ["DELETE FROM edu_report_domains","UPDATE edu_report_domains SET domain='ROLE_PV_ANALYST'"])await assert.rejects(db.exec(sql),e=>e.code==='23514');
 const multi=report(await uid('edu-domain')).replace("'ROLE_CASE_PROCESSOR'","NULL").replace("'progress.pdf'","'multi-progress.pdf'");
 await db.exec('BEGIN;'+multi+";INSERT INTO edu_report_domains(report_id,domain) SELECT r.id,d.domain FROM edu_progress_reports r CROSS JOIN (VALUES('ROLE_CASE_PROCESSOR'),('ROLE_MEDICAL_REVIEWER')) d(domain) WHERE r.file_name='multi-progress.pdf';COMMIT;");
 try{await db.exec('BEGIN;'+multi.replace("multi-progress.pdf","incomplete-progress.pdf")+';COMMIT;');assert.fail('Missing scope accepted')}catch(e){await db.exec('ROLLBACK');assert.equal(e.code,'23514');}
 for(const table of ['edu_work_orders','edu_tasks','edu_students','edu_colleges','edu_management_changes'])await assert.rejects(db.exec(`DELETE FROM ${table}`),e=>e.code==='23514');
 for(const table of ['edu_task_submissions','edu_task_feedback','edu_submission_documents','edu_progress_reports'])await assert.rejects(db.exec(`DELETE FROM ${table}`),e=>e.code==='23514');
 await assert.rejects(db.exec("UPDATE users SET role='ROLE_CASE_PROCESSOR' WHERE username='edu-student'"),e=>e.code==='23514');
 const legacySnapshot=(await db.query(`SELECT structured_json FROM edu_task_submissions WHERE task_id=${tid} ORDER BY id LIMIT 1`)).rows[0];assert.deepEqual(legacySnapshot.structured_json,{});
 await assert.rejects(db.exec(`UPDATE edu_tasks SET workbench_version=2 WHERE id=${tid}`),e=>e.code==='23514');
 await db.exec(task(studentId,ca,await uid('edu-alpha')).replace('college_id,student_id,assigned_by','workbench_version,college_id,student_id,assigned_by').replace('VALUES(','VALUES(2,'));const advanced=(await db.query('SELECT id FROM edu_tasks WHERE workbench_version=2 ORDER BY id DESC LIMIT 1')).rows[0].id;
 const versioned=submission().replace(`VALUES(${tid},`,`VALUES(${advanced},`);
 await assert.rejects(db.exec(versioned),e=>e.code==='23514');
 const evidence={version:2,domain:'ROLE_CASE_PROCESSOR',stage:'Case intake',inputs:{sourceReference:'Synthetic source'},outputs:{readiness:'Ready for review',missingFields:[]}};
 const withSnapshot=(value)=>versioned.replace('evidence_json,created_at','structured_json,evidence_json,created_at').replace("'{}'::jsonb,CURRENT_TIMESTAMP",`'${JSON.stringify(value)}'::jsonb,'{}'::jsonb,CURRENT_TIMESTAMP`);
 await assert.rejects(db.exec(withSnapshot({...evidence,stage:'Duplicate review'})),e=>e.code==='23514');
 await db.exec(withSnapshot(evidence));await assert.rejects(db.exec(`UPDATE edu_task_submissions SET structured_json='{}' WHERE task_id=${advanced}`),e=>e.code==='23514');
 await db.exec(task(studentId,ca,await uid('edu-alpha')).replace('college_id,student_id,assigned_by','workbench_version,college_id,student_id,assigned_by').replace('VALUES(','VALUES(3,'));
 const practical=(await db.query('SELECT id FROM edu_tasks WHERE workbench_version=3 ORDER BY id DESC LIMIT 1')).rows[0].id;
 const practicalSnapshot=(value)=>withSnapshot(value).replace(`VALUES(${advanced},`,`VALUES(${practical},`);
 await assert.rejects(db.exec(practicalSnapshot(evidence)),e=>e.code==='23514');
 await assert.rejects(db.exec(practicalSnapshot({...evidence,version:3})),e=>e.code==='23514');
 await db.exec(practicalSnapshot({...evidence,version:3,sourcePacket:{title:'Fictional source'}}));
 await assert.rejects(db.exec(`UPDATE edu_tasks SET workbench_version=2 WHERE id=${practical}`),e=>e.code==='23514');
 console.log('PASS V29 practical source packets: version matching, required preserved source and immutable definition');
 console.log('PASS V27 versioned domain workbooks: preserved legacy evidence, immutable task specification, source/stage matching and append-only calculated snapshots');
 console.log('PASS V25 multi-domain reports and V24 college-sequenced IDs and mandatory seven-domain enrollment and single active all-domain admin upgrade and college workflow schema: college-bound unique Student IDs, fixed enrollment and task recipients, seven-domain stage integrity, scoped approvals/assignment/report authors, current revisions, composite FKs and immutable submissions/feedback/documents/reports');
}finally{await db.close();}
