import {render,screen,fireEvent} from '@testing-library/react';
import {beforeEach,expect,it,vi} from 'vitest';
import {IndustryWorkbook,WorkResults} from './IndustryWorkbook';
import type {WorkSpec} from './IndustryWorkbook';
const m=vi.hoisted(()=>({api:vi.fn()}));vi.mock('../config/api',()=>({apiRequest:m.api}));
const spec:WorkSpec={version:2,domain:'ROLE_PV_ANALYST',stage:'Trend analysis',purpose:'Compare a defined medicine-event dataset',steps:['Verify source','Review calculations'],limitation:'Exploratory measures, not causality',fields:[{key:'a',label:'A: target medicine + target event',type:'number',required:true,choices:[],max:1000000000}]};
beforeEach(()=>vi.clearAllMocks());
it('calculates on the assigned task and clears outdated output on input changes',async()=>{m.api.mockResolvedValue({version:2,stage:'Trend analysis',outputs:{reportingOddsRatio:2.1111,readiness:'Ready for review'}});const change=vi.fn();render(<IndustryWorkbook id={9} spec={spec} values={{a:'10'}} finalWork={false} onChange={change}/>);expect(screen.getByRole('table')).toBeInTheDocument();fireEvent.click(screen.getByRole('button',{name:'Calculate / validate draft'}));await screen.findByText('2.1111');expect(m.api).toHaveBeenCalledWith('/api/education/tasks/9/workbench/preview','POST',{workbook:{a:'10'}});fireEvent.change(screen.getByLabelText('A: target medicine + target event'),{target:{value:'11'}});expect(change).toHaveBeenCalledWith({a:'11'});expect(screen.queryByText('2.1111')).not.toBeInTheDocument();});
it('displays server validation errors without invented numeric outputs',async()=>{m.api.mockRejectedValue(new Error('Disproportionality requires non-zero row and column totals'));render(<IndustryWorkbook id={9} spec={spec} values={{a:'0'}} finalWork onChange={()=>{}}/>);fireEvent.click(screen.getByRole('button',{name:'Calculate / validate draft'}));await screen.findByRole('alert');expect(screen.queryByRole('region',{name:'Structured calculation results'})).not.toBeInTheDocument();});
it('keeps saved results readable for reviewers with missing-field detail',()=>{render(<WorkResults work={{version:2,stage:'Quality conclusion',outputs:{missingFields:['Assign a corrective action owner'],findings:2}}}/>);expect(screen.getByText('Assign a corrective action owner')).toBeInTheDocument();expect(screen.getByText('Quality conclusion')).toBeInTheDocument();});
it('shows the training source packet and records a row-level decision',()=>{
 const change=vi.fn();
 const practical:WorkSpec={...spec,version:3,packet:{title:'Training intake desk',context:'Fictional report',actionLabel:'Decision',rows:[{id:'P01',source:'Patient reference present',choices:['Present','Missing']}]},fields:[{key:'row_P01',label:'P01 — Decision',type:'select',required:true,choices:['Present','Missing'],max:100}]};
 render(<IndustryWorkbook id={10} spec={practical} values={{}} finalWork={false} onChange={change}/>);
 expect(screen.getByText('Patient reference present')).toBeInTheDocument();
 fireEvent.change(screen.getByLabelText('P01 — Decision'),{target:{value:'Present'}});
 expect(change).toHaveBeenCalledWith({row_P01:'Present'});
});
it('renders preserved practical source packets with reviewer results',()=>{
 render(<WorkResults work={{version:3,stage:'Case intake',sourcePacket:{title:'Training intake desk',context:'Fictional report',actionLabel:'Decision',rows:[{id:'P01',source:'Patient reference present',choices:['Present']}]},outputs:{decisionsRecorded:1}}}/>);
 expect(screen.getByText('Preserved training source · Training intake desk')).toBeInTheDocument();
 expect(screen.getByText('Decisions Recorded')).toBeInTheDocument();
});
it('ignores a delayed preview if the student changes the source decision while waiting',async()=>{
 let resolve!: (value:unknown)=>void;
 m.api.mockReturnValue(new Promise(r=>{resolve=r;}));
 render(<IndustryWorkbook id={9} spec={spec} values={{a:'10'}} finalWork={false} onChange={()=>{}}/>);
 fireEvent.click(screen.getByRole('button',{name:'Calculate / validate draft'}));
 fireEvent.change(screen.getByLabelText('A: target medicine + target event'),{target:{value:'11'}});
 resolve({version:2,stage:'Trend analysis',outputs:{reportingOddsRatio:2.1111}});
 await screen.findByRole('button',{name:'Calculate / validate draft'});
 expect(screen.queryByText('2.1111')).not.toBeInTheDocument();
});
