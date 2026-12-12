import { render, screen, fireEvent, waitFor, } from '@testing-library/react';
import { beforeEach, describe, it, expect, vi } from 'vitest';
import { PublicAccess } from './PublicAccess';
import { apiRequest } from '../config/api';
vi.mock('../config/api',()=>({apiRequest:vi.fn()}));
vi.mock('./LoginPage',()=>({LoginPage:()=> <div>Sign in screen</div>}));
const roles=[{role:'ROLE_MEDICAL_REVIEWER',name:'Medical Reviewer',fields:['medicalQualification','specialization']},{role:'ROLE_CASE_PROCESSOR',name:'Case Processor',fields:['training']}];
const request=vi.mocked(apiRequest);
beforeEach(()=>{vi.resetAllMocks();window.history.replaceState(null,'','/#/register');request.mockImplementation(async(path)=>path==='/api/auth/access-roles'?roles:path==='/api/auth/role-selection'?{selectionToken:'server-signed-role'}:{message:'Request received. Administrator approval required.'});});
describe('Public user access',()=>{
 it('keeps sign in on its own route without account cards',()=>{window.history.replaceState(null,'','/#/login');render(<PublicAccess/>);expect(screen.getByText('Sign in screen')).toBeInTheDocument();expect(screen.queryByRole('button',{name:/Request access as/})).not.toBeInTheDocument();});
 it('offers supported roles without a public administrator registration',async()=>{render(<PublicAccess/>);expect(await screen.findByRole('button',{name:'Request access as Medical Reviewer'})).toBeInTheDocument();expect(screen.queryByRole('button',{name:/Administrator/})).not.toBeInTheDocument();expect(screen.queryByText('Sign in screen')).not.toBeInTheDocument();});
 it('binds the selected role to a server token, shows relevant fields and submits a real request',async()=>{
  const fallback=request.getMockImplementation()!;request.mockImplementation(async(path,...args)=>path.startsWith('/api/medical-teams/invitations/code/')?{teamCode:'MR-TL-001',name:'Medical Team',leadName:'Medical Lead',remainingSeats:9,registrationKey:'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'}:fallback(path,...args));
  render(<PublicAccess/>);await waitFor(()=>expect(screen.getAllByRole('button',{name:/Request access as/})).toHaveLength(2));fireEvent.click(screen.getByRole('button',{name:'Request access as Medical Reviewer'}));
  await screen.findByRole('heading',{name:'Medical Reviewer registration'});
  fireEvent.change(screen.getByLabelText('Team Lead ID'),{target:{value:'MR-TL-001'}});fireEvent.click(screen.getByRole('button',{name:'Verify Team Lead'}));await screen.findByText(/Selected: MR-TL-001/);
  expect(screen.queryByLabelText('Training')).not.toBeInTheDocument();expect(screen.getByLabelText('Department').tagName).toBe('SELECT');expect(screen.getByLabelText('Medical Qualification').tagName).toBe('SELECT');
  const entries={'Full name':'Synthetic Reviewer','Employee ID':'EMP-1','Official email address':'reviewer@example.test','Mobile number':'+12345678901','Department':'Safety','Designation':'Physician','Organization':'Synthetic Org','Username':'reviewer','Password':'SyntheticPassword123!','Confirm password':'SyntheticPassword123!','Medical Qualification':'MD','Specialization':'Clinical pharmacology','Reason for access':'Assigned review work'};
  for(const [name,value] of Object.entries(entries))fireEvent.change(screen.getByLabelText(new RegExp('^'+name+'$','i')),{target:{value}});
  fireEvent.click(screen.getByRole('button',{name:'Submit access request'}));await screen.findByRole('heading',{name:'Request submitted'});
  expect(request).toHaveBeenCalledWith('/api/auth/register','POST',expect.objectContaining({selectionToken:'server-signed-role',teamRegistrationKey:'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa',details:{medicalQualification:'MD',specialization:'Clinical pharmacology'}}));
 });
 it('shows password recovery and never places the reset token in the page',async()=>{
  window.history.replaceState(null,'','/#/reset-password?token=synthetic-single-use-token');render(<PublicAccess/>);
  expect(window.location.hash).toBe('#/reset-password');expect(screen.queryByText('synthetic-single-use-token')).not.toBeInTheDocument();
  fireEvent.change(screen.getByLabelText('New password'),{target:{value:'UpdatedPassword123!'}});fireEvent.change(screen.getByLabelText('Confirm password'),{target:{value:'UpdatedPassword123!'}});fireEvent.click(screen.getByRole('button',{name:'Change password'}));
  await waitFor(()=>expect(request).toHaveBeenCalledWith('/api/auth/reset-password','POST',{token:'synthetic-single-use-token',password:'UpdatedPassword123!',confirmPassword:'UpdatedPassword123!'}));
 });
 it('submits generic recovery requests',async()=>{
  window.history.replaceState(null,'','/#/forgot-password');render(<PublicAccess/>);fireEvent.change(screen.getByLabelText('Official email or username'),{target:{value:'unknown@example.test'}});fireEvent.click(screen.getByRole('button',{name:'Request administrator review'}));await waitFor(()=>expect(request).toHaveBeenCalledWith('/api/auth/forgot-password','POST',{identifier:'unknown@example.test'}));
 });
 it('shows registration API errors and permits retry',async()=>{render(<PublicAccess/>);await screen.findByRole('button',{name:'Request access as Medical Reviewer'});request.mockRejectedValueOnce(new Error('Service unavailable'));fireEvent.click(screen.getByRole('button',{name:'Request access as Medical Reviewer'}));expect(await screen.findByRole('alert')).toHaveTextContent('Service unavailable');expect(screen.getByRole('button',{name:'Retry registration'})).toBeEnabled();});
});

describe('account catalogue availability',()=>{
 it('renders all seven public cards immediately while the service is pending',()=>{
  request.mockImplementation(()=>new Promise(()=>{}));render(<PublicAccess/>);
  expect(screen.getAllByRole('button',{name:/Request access as/})).toHaveLength(7);
  expect(screen.queryByText(/Loading account types/)).not.toBeInTheDocument();
  expect(screen.queryByRole('button',{name:/Administrator/})).not.toBeInTheDocument();
 });
 it('keeps cards visible on failure and retries the connection successfully',async()=>{
  request.mockRejectedValueOnce(new Error('Offline'));render(<PublicAccess/>);
  expect(await screen.findByRole('status')).toHaveTextContent('temporarily unavailable');
  expect(screen.getAllByRole('button',{name:/Request access as/})).toHaveLength(7);
  fireEvent.click(screen.getByRole('button',{name:'Retry connection'}));
  await waitFor(()=>expect(screen.queryByText(/temporarily unavailable/)).not.toBeInTheDocument());
  await waitFor(()=>expect(screen.getAllByRole('button',{name:/Request access as/})).toHaveLength(2));
 });
 it('does not open registration or invent a selection token when the service is down',async()=>{
  request.mockRejectedValue(new Error('Offline'));render(<PublicAccess/>);
  fireEvent.click(screen.getByRole('button',{name:'Request access as Medical Reviewer'}));
  expect(await screen.findByRole('alert')).toHaveTextContent('Offline');
  expect(screen.queryByRole('heading',{name:'Medical Reviewer registration'})).not.toBeInTheDocument();
  expect(request).not.toHaveBeenCalledWith('/api/auth/register',expect.anything(),expect.anything());
 });
});

describe('dedicated role access pages',()=>{
 it('opens the selected role registration directly from the legacy staff catalog',async()=>{render(<PublicAccess/>);const link=screen.getByRole('link',{name:'New registration for Medical Reviewer'});expect(link).toHaveAttribute('href','#/access/ROLE_MEDICAL_REVIEWER/register');fireEvent.click(link);await screen.findByRole('heading',{name:'Medical Reviewer registration'});expect(screen.queryByText('Sign in screen')).not.toBeInTheDocument();});
 it('shows only the selected role and its three access tabs',()=>{window.history.replaceState(null,'','/#/access/ROLE_MEDICAL_REVIEWER/admin');render(<PublicAccess/>);expect(screen.getByRole('heading',{name:'Medical Reviewer'})).toBeInTheDocument();expect(screen.getByRole('navigation',{name:'Role access tabs'})).toBeInTheDocument();expect(screen.getByRole('link',{name:'Role Admin login'})).toHaveAttribute('aria-current','page');expect(screen.queryByRole('heading',{name:'Case Processor'})).not.toBeInTheDocument();});
 it('restores a role-specific registration page on direct navigation',async()=>{window.history.replaceState(null,'','/#/access/ROLE_CASE_PROCESSOR/register');render(<PublicAccess/>);await screen.findByRole('heading',{name:'Case Processor registration'});expect(screen.queryByLabelText('Medical Qualification')).not.toBeInTheDocument();expect(screen.getByLabelText('Training')).toBeInTheDocument();});
});

it('team registration links retain their team context and show the receiving Lead',async()=>{
 window.history.replaceState(null,'','/#/access/ROLE_CASE_PROCESSOR/register?team=aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa');
 request.mockImplementation(async(path)=>path==='/api/auth/access-roles'?roles:path.startsWith('/api/processing-teams/invitations/')?{teamCode:'CP-TL-001',name:'Intake Team',leadName:'Team Lead One',remainingSeats:7}:{selectionToken:'server-signed-role'});
 render(<PublicAccess/>);await screen.findByRole('heading',{name:'Case Processor registration'});expect(screen.getByText('Intake Team · CP-TL-001')).toBeVisible();expect(screen.getByText(/Team Lead: Team Lead One/)).toBeVisible();expect(screen.queryByRole('navigation',{name:'Role access tabs'})).not.toBeInTheDocument();expect(screen.queryByLabelText('Team Lead ID')).not.toBeInTheDocument();
});
it('closed or invalid team links do not silently fall back to generic signup',async()=>{
 window.history.replaceState(null,'','/#/access/ROLE_CASE_PROCESSOR/register?team=aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa');request.mockImplementation(async(path)=>{if(path.startsWith('/api/processing-teams/invitations/'))throw Error('Team registration is closed');return path==='/api/auth/access-roles'?roles:{selectionToken:'server-signed-role'};});render(<PublicAccess/>);expect(await screen.findByRole('alert')).toHaveTextContent('Team registration is closed');expect(screen.queryByRole('button',{name:'Submit access request'})).not.toBeInTheDocument();
});

it('verifies a Team Lead ID before routing an employee registration',async()=>{
 window.history.replaceState(null,'','/#/access/ROLE_CASE_PROCESSOR/register');
 request.mockImplementation(async(path)=>path==='/api/auth/access-roles'?roles:path.includes('/invitations/code/')?{teamCode:'CP-TL-001',name:'Intake Team',leadName:'Lead One',remainingSeats:5,registrationKey:'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'}:path==='/api/auth/role-selection'?{selectionToken:'server-signed-role'}:{message:'Request submitted'});
 render(<PublicAccess/>);await screen.findByRole('heading',{name:'Case Processor registration'});
 expect(screen.getByRole('button',{name:'Submit access request'})).toBeDisabled();
 fireEvent.change(screen.getByLabelText('Team Lead ID'),{target:{value:'CP-TL-001'}});fireEvent.click(screen.getByRole('button',{name:'Verify Team Lead'}));
 await screen.findByText('Selected: CP-TL-001 · Intake Team · Team Lead: Lead One');
 const entries={'Full name':'Synthetic Processor','Employee ID':'EMP-NEW','Official email address':'new@example.test','Mobile number':'+15551234567','Organization':'Synthetic Org','Username':'new.processor','Password':'SyntheticPassword123!','Confirm password':'SyntheticPassword123!','Reason for access':'Team source processing'};
 for(const select of document.querySelectorAll<HTMLSelectElement>('.pa-registration select'))fireEvent.change(select,{target:{value:select.options[1].value}});
 for(const [name,value]of Object.entries(entries))fireEvent.change(screen.getByLabelText(name),{target:{value}});
 fireEvent.click(screen.getByRole('button',{name:'Submit access request'}));await screen.findByRole('heading',{name:'Request submitted'});
 expect(request).toHaveBeenCalledWith('/api/auth/register','POST',expect.objectContaining({teamRegistrationKey:'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'}));
});
it('clears the selected team when its ID is edited and does not accept a closed team',async()=>{
 window.history.replaceState(null,'','/#/access/ROLE_CASE_PROCESSOR/register');
 request.mockImplementation(async(path)=>path==='/api/auth/access-roles'?roles:path.includes('/invitations/code/')?{teamCode:'CP-TL-001',name:'Intake Team',leadName:'Lead One',remainingSeats:5,registrationKey:'aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa'}:{selectionToken:'server-signed-role'});
 render(<PublicAccess/>);await screen.findByRole('heading',{name:'Case Processor registration'});fireEvent.change(screen.getByLabelText('Team Lead ID'),{target:{value:'CP-TL-001'}});fireEvent.click(screen.getByRole('button',{name:'Verify Team Lead'}));await screen.findByText(/Selected: CP-TL-001/);
 fireEvent.change(screen.getByLabelText('Team Lead ID'),{target:{value:'CP-TL-002'}});expect(screen.getByRole('button',{name:'Submit access request'})).toBeDisabled();
 request.mockRejectedValueOnce(new Error('This team registration link is unavailable'));fireEvent.click(screen.getByRole('button',{name:'Verify Team Lead'}));expect(await screen.findByRole('alert')).toHaveTextContent('unavailable');expect(screen.getByRole('button',{name:'Submit access request'})).toBeDisabled();
});

it('shows separate user/college login actions and student registration without fetching role cards',()=>{window.history.replaceState(null,'','/#/home');render(<PublicAccess/>);expect(screen.getByRole('heading',{level:1})).toHaveTextContent('Safer decisions.');const nav=screen.getByRole('navigation',{name:'Public site'});expect(nav.querySelectorAll('a')).toHaveLength(4);expect(nav.querySelector('a[href="#/careers"]')).not.toBeNull();expect(screen.getByRole('link',{name:'User Login'})).toHaveAttribute('href','#/login');expect(screen.getByRole('link',{name:'Student registration'})).toHaveAttribute('href','#/students/register');expect(screen.queryByRole('heading',{name:'Case Processor'})).not.toBeInTheDocument();expect(document.querySelector('#account-types')).toBeNull();expect(screen.getByRole('link',{name:'College Administration Login'})).toHaveAttribute('href','#/login/college-administration');expect(request).not.toHaveBeenCalled();});

it('clears an old staff registration selection when returning to the catalog',async()=>{window.history.replaceState(null,'','/#/access/ROLE_AUDITOR/register');render(<PublicAccess/>);await screen.findByRole('heading',{name:'Auditor / Viewer registration'});window.location.hash='/register';await screen.findByRole('link',{name:'New registration for Medical Reviewer'});expect(screen.queryByRole('heading',{name:'Auditor / Viewer registration'})).not.toBeInTheDocument();});
