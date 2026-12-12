import {render,screen,fireEvent,waitFor} from '@testing-library/react';
import {it,expect,vi} from 'vitest';
import {CareersPortal} from './CareersPortal';
const login=vi.hoisted(()=>vi.fn());
vi.mock('../context/AuthContext',()=>({useAuth:()=>({login,error:null,isLoading:false,clearError:vi.fn()})}));
it('uses a dedicated college-issued student credential and separates officer sign-in',async()=>{
 login.mockResolvedValue(false);
 render(<CareersPortal/>);
 fireEvent.change(screen.getByLabelText('College-issued placement ID'),{target:{value:'CAREER-COLLEGE-0001'}});
 fireEvent.change(screen.getByLabelText('Password'),{target:{value:'ExamplePassword!'}});
 fireEvent.click(screen.getByRole('button',{name:'Sign in to Careers'}));
 await waitFor(()=>expect(login).toHaveBeenCalledWith('CAREER-COLLEGE-0001','ExamplePassword!',{loginPortal:'PLACEMENT_STUDENT'}));
 fireEvent.click(screen.getByRole('button',{name:/College Placement Officer/}));
 expect(screen.getByLabelText('Username or email')).toHaveValue('');
 fireEvent.change(screen.getByLabelText('Username or email'),{target:{value:'college-officer'}});
 fireEvent.change(screen.getByLabelText('Password'),{target:{value:'OfficerPassword!'}});
 fireEvent.click(screen.getByRole('button',{name:'Sign in to Careers'}));
 await waitFor(()=>expect(login).toHaveBeenCalledWith('college-officer','OfficerPassword!',{loginPortal:'PLACEMENT_OFFICER'}));
});
