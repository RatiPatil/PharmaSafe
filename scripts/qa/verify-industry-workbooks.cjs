// Runs against the isolated H2 browser server only; never adds production training data.
const fs=require('node:fs');const path=require('node:path');
module.exports=async({admin,collegeAdmin,otherAdmin,student,one,alpha,origin,raw,qaDirectory})=>{
 fs.mkdirSync(path.join(qaDirectory,'documents'),{recursive:true});
 const catalog=(await raw(collegeAdmin,'/api/education/catalog')).value;
 for(const domain of catalog.domains){
  const title='Structured workflow '+domain.name;const stage=domain.stages.at(-1);let id;
  if(domain.code==='ROLE_PV_ANALYST'){
   await collegeAdmin.goto(origin+'/#/education/'+domain.code+'/assign');const form=collegeAdmin.getByRole('form',{name:'Assign student work',exact:true});await form.waitFor();if(!await form.getByLabel('Require structured industry workbench evidence',{exact:true}).isChecked())throw Error('New UI assignments must enable structured work by default');
   await form.getByLabel('Include hands-on training source packet',{exact:true}).uncheck();
   for(const [label,value]of Object.entries({'Task title':title,'Student ID':one,'Task deadline':new Date(Date.now()+86400000).toISOString().slice(0,16),'Task description':'Synthetic source-based industry workflow','Instructions and expected evidence':'Verify references, calculations and limitations before review'}))await form.getByLabel(label,{exact:true}).fill(value);await form.getByLabel('Domain stage',{exact:true}).selectOption(stage);const response=collegeAdmin.waitForResponse(r=>r.url().endsWith('/api/education/tasks')&&r.request().method()==='POST');await form.getByRole('button',{name:'Assign domain work',exact:true}).click();const result=await response;if(result.status()!==201)throw Error('Structured form assignment '+await result.text());id=(await result.json())[0].id;
  }else{const result=await raw(collegeAdmin,'/api/education/tasks','POST',{collegeId:alpha.id,domain:domain.code,stage,title,description:'Synthetic source-based industry workflow',instructions:'Verify source evidence and complete structured checks',dueAt:new Date(Date.now()+86400000).toISOString(),recipientMode:'INDIVIDUAL',studentCode:one,structuredWork:true,requireDocument:false});if(result.status!==201)throw Error('Structured assignment '+JSON.stringify(result));id=result.value[0].id;}
  const task=(await raw(student,'/api/education/tasks/'+id)).value;const inputs={};for(const f of task.workbenchSpec.fields)inputs[f.key]=f.type==='select'?f.choices[0]:f.type==='date'?(['periodStart','dayZero'].includes(f.key)?'2026-01-01':f.key==='periodEnd'?'2026-01-31':'2026-02-01'):f.type==='number'?'0':'Synthetic source and documented reasoning';
  if(domain.code==='ROLE_QUALITY_REVIEWER')inputs.checksReviewed='10';if(domain.code==='ROLE_SAFETY_MANAGER')Object.assign(inputs,{openingBacklog:'20',receivedCount:'10',completedCount:'5'});if(domain.code==='ROLE_AUDITOR')Object.assign(inputs,{populationCount:'100',sampleCount:'10'});if(domain.code==='ROLE_REPORTING_SPECIALIST')Object.assign(inputs,{ruleDays:'15',submittedDate:'',ackReference:''});if(domain.code==='ROLE_PV_ANALYST')Object.assign(inputs,{a:'10',b:'90',c:'5',d:'95'});
  await student.goto(origin+'/#/education/'+domain.code+'/work');await student.getByRole('row').filter({hasText:title}).getByRole('button',{name:'Open student assignment',exact:true}).click();let form=student.getByRole('form',{name:'Student work response',exact:true});await form.waitFor();
  for(const field of task.workbenchSpec.fields){const element=form.getByLabel(field.label,{exact:true});if(field.type==='select')await element.selectOption(inputs[field.key]);else await element.fill(inputs[field.key]);}
  for(const field of domain.evidenceFields){const element=form.getByLabel(field.label,{exact:true});if(field.choices.length)await element.selectOption(field.choices[0]);else await element.fill('Synthetic source, reasoning and limitations documented.');}
  await form.getByLabel('Work completed',{exact:true}).fill('Verified source and structured evidence for the assigned stage');await form.getByRole('button',{name:'Calculate / validate draft',exact:true}).click();await form.getByRole('region',{name:'Structured calculation results'}).waitFor();
  if(domain.code==='ROLE_PV_ANALYST'){
   await form.getByText('2.1111111',{exact:true}).waitFor();await form.getByRole('button',{name:'Save student response',exact:true}).click();await student.getByText('Your response and document were saved. Previous submissions remain preserved.',{exact:true}).waitFor();await student.reload();await student.getByRole('row').filter({hasText:title}).getByRole('button',{name:'Open student assignment',exact:true}).click();form=student.getByRole('form',{name:'Student work response',exact:true});await form.getByRole('button',{name:'Continue from latest saved response',exact:true}).click();if(await form.getByLabel('A: target medicine + target event',{exact:true}).inputValue()!=='10')throw Error('Saved PV workbook cannot be resumed');
  }
  await form.getByLabel('Response status',{exact:true}).selectOption('SUBMITTED');await form.getByRole('button',{name:'Save student response',exact:true}).click();await student.getByText('Your completed work is submitted. Your College Administration will review it and provide feedback.',{exact:true}).waitFor();const saved=(await raw(collegeAdmin,'/api/education/tasks/'+id)).value;if(saved.submissions.content[0].structuredWork.version!==2)throw Error('Structured evidence was not persisted');if((await raw(otherAdmin,'/api/education/tasks/'+id)).status!==403)throw Error('Cross-college structured evidence leaked');
  const reviewed=await raw(collegeAdmin,'/api/education/tasks/'+id+'/review','POST',{expectedVersion:saved.rowVersion,outcome:'COMPLETED',feedback:'Source inputs, computations and rationale independently reviewed'});if(reviewed.status!==200)throw Error('Structured review failed '+JSON.stringify(reviewed));
  for(const width of domain.code==='ROLE_PV_ANALYST'?[1440,768,390]:[1440]){await student.setViewportSize({width,height:1000});if(await student.evaluate(()=>document.documentElement.scrollWidth>innerWidth+1))throw Error('Structured workbook overflow '+domain.code+' '+width);await student.screenshot({path:path.join(qaDirectory,'screens','industry-'+domain.code+'-'+width+'.png'),fullPage:false});}await student.setViewportSize({width:1440,height:1000});
 }
 // Exercise the new practical packet through the unchanged assignment and review flow.
 for(const domain of catalog.domains){
  const title='Practical source desk '+domain.name,stage=domain.stages.at(-1);
  await collegeAdmin.goto(origin+'/#/education/'+domain.code+'/assign');
  const assignment=collegeAdmin.getByRole('form',{name:'Assign student work',exact:true});await assignment.waitFor();
  if(!await assignment.getByLabel('Include hands-on training source packet',{exact:true}).isChecked())throw Error('Practical mode not enabled for new assignments');
  await assignment.getByLabel('Domain stage',{exact:true}).selectOption(stage);
  await assignment.getByRole('button',{name:'Use practical starter',exact:true}).click();
  await assignment.getByLabel('Task title',{exact:true}).fill(title);
  await assignment.getByLabel('Student ID',{exact:true}).fill(one);
  await assignment.getByLabel('Task deadline',{exact:true}).fill(new Date(Date.now()+86400000).toISOString().slice(0,16));
  const pending=collegeAdmin.waitForResponse(r=>r.url().endsWith('/api/education/tasks')&&r.request().method()==='POST');
  await assignment.getByRole('button',{name:'Assign domain work',exact:true}).click();const response=await pending;if(response.status()!==201)throw Error(await response.text());
  const id=(await response.json())[0].id, task=(await raw(student,'/api/education/tasks/'+id)).value;
  if(task.workbenchVersion!==3||!task.workbenchSpec.packet.rows.length)throw Error('Missing practical source packet');
  await student.goto(origin+'/#/education/'+domain.code+'/work');
  await student.getByRole('row').filter({hasText:title}).getByRole('button',{name:'Open student assignment',exact:true}).click();
  const form=student.getByRole('form',{name:'Student work response',exact:true});await form.waitFor();
  await form.getByRole('region',{name:'Training source desk'}).waitFor();
  for(const f of task.workbenchSpec.fields){const input=form.getByLabel(f.label,{exact:true});if(f.type==='select')await input.selectOption(f.choices[0]);else await input.fill(f.type==='date'?'2026-09-11':'Fictional source evidence and reasoned next action');}
  for(const f of domain.evidenceFields){const input=form.getByLabel(f.label,{exact:true});if(f.choices.length)await input.selectOption(f.choices[0]);else await input.fill('Fictional source summary and limitations');}
  await form.getByLabel('Work completed',{exact:true}).fill('Reviewed all source rows and recorded decisions');
  await form.getByRole('button',{name:'Calculate / validate draft',exact:true}).click();await form.getByRole('region',{name:'Structured calculation results'}).waitFor();
  for(const width of [1440,390]){await student.setViewportSize({width,height:1000});if(await student.evaluate(()=>document.documentElement.scrollWidth>innerWidth+1))throw Error('Practical desk overflow '+domain.code);await student.screenshot({path:path.join(qaDirectory,'screens','practical-'+domain.code+'-'+width+'.png'),fullPage:false});}
  await student.setViewportSize({width:1440,height:1000});
  await form.getByLabel('Response status',{exact:true}).selectOption('SUBMITTED');
  await form.getByRole('button',{name:'Save student response',exact:true}).click();
  await student.getByText('Your completed work is submitted. Your College Administration will review it and provide feedback.',{exact:true}).waitFor();
  const saved=(await raw(collegeAdmin,'/api/education/tasks/'+id)).value,snapshot=saved.submissions.content[0].structuredWork;
  if(snapshot.version!==3||!snapshot.sourcePacket.rows.length)throw Error('Practical evidence source not preserved');
  if((await raw(otherAdmin,'/api/education/tasks/'+id)).status!==403)throw Error('Practical evidence scope leak');
  if((await raw(collegeAdmin,'/api/education/tasks/'+id+'/review','POST',{expectedVersion:saved.rowVersion,outcome:'COMPLETED',feedback:'Reviewed source decisions and deliverable'})).status!==200)throw Error('Practical review failed');
 }
 console.log('PASS seven practical source desks: college starter, operational row decisions, server calculations, review, scope and responsive browser layouts');
 const report=await raw(admin,'/api/education/reports','POST',{studentCode:one});if(report.status!==201)throw Error('Structured progress PDF '+JSON.stringify(report));const pdf=await admin.request.get(origin+'/api/education/reports/'+report.value.id+'/pdf');const bytes=await pdf.body();if(!bytes.subarray(0,4).equals(Buffer.from('%PDF')))throw Error('Structured report PDF invalid');fs.writeFileSync(path.join(qaDirectory,'documents','industry-seven-domain-progress.pdf'),bytes);
 await admin.goto(origin+'/#/education');console.log('PASS seven structured domain browser workflows: server calculations, required evidence, submissions, independent completion review, PV draft resume after reload, protected scope, responsive screens and preserved PDF');
};
