import { render, screen, waitFor, fireEvent, act } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import App from './App';

describe('PharmaSafe Frontend - Stage 2 Authentication', () => {
  beforeEach(() => {
    window.history.replaceState(null,"","/#/login");
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
  });

  it('shows an editable login immediately while the initial session request is pending',()=>{
    vi.stubGlobal('fetch',vi.fn(()=>new Promise(()=>{})));
    render(<App/>);
    expect(screen.getByRole('button',{name:/Log In to PharmaSafe/i})).toBeEnabled();
    fireEvent.change(screen.getByLabelText(/Username/i),{target:{value:'ready-to-sign-in'}});
    expect(screen.getByLabelText(/Username/i)).toHaveValue('ready-to-sign-in');
    expect(screen.queryByRole('navigation', {name:/workspace/i})).not.toBeInTheDocument();
    expect(screen.queryByText('Verifying PharmaSafe Session Security...')).not.toBeInTheDocument();
  });
  it('ignores a late startup response after successful sign-in and does not wait for CSRF prefetch',async()=>{
    let finishInitial!:(value:unknown)=>void;let checks=0;
    const verified={id:99,username:'fast-admin',role:'ROLE_ADMIN',enabled:true,locked:false,createdAt:new Date().toISOString()};
    vi.stubGlobal('fetch',vi.fn((url:string)=>{
      if(url.includes('/api/auth/me'))return ++checks===1?new Promise(resolve=>{finishInitial=resolve;}):Promise.resolve({ok:true,json:async()=>verified});
      if(url.includes('/api/auth/login'))return Promise.resolve({ok:true,json:async()=>({success:true,user:verified})});
      if(url.includes('/api/auth/csrf'))return new Promise(()=>{});
      if(url.includes('/api/workspace/assignees'))return Promise.resolve({ok:true,json:async()=>[]});
      if(url.includes('/api/workspace/overview'))return Promise.resolve({ok:true,json:async()=>({states:{},totalCases:0})});
      return Promise.resolve({ok:true,json:async()=>({content:[],totalElements:0,totalPages:0})});
    }));
    render(<App/>);fireEvent.change(screen.getByLabelText(/Username/i),{target:{value:'fast-admin'}});fireEvent.change(screen.getByLabelText(/^Password/i),{target:{value:'SyntheticPassword123!'}});fireEvent.click(screen.getByRole('button',{name:/Log In to PharmaSafe/i}));
    // Allow the protected lazy workspace chunk to compile in the test runner;
    // the unresolved CSRF/startup requests must still not block sign-in.
    await waitFor(()=>expect(screen.getByRole('navigation', {name:/navigation/i})).toBeInTheDocument(),{timeout:4000});
    await act(async()=>{finishInitial({ok:false,status:401});await Promise.resolve();});
    expect(screen.getByRole('navigation', {name:/navigation/i})).toBeInTheDocument();expect(screen.queryByRole('heading',{name:'Sign in to PharmaSafe'})).not.toBeInTheDocument();
  });

  it('shows a recoverable login screen when session restoration cannot reach the server', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')));
    render(<App />);
    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Log In to PharmaSafe/i })).toBeEnabled();
      expect(screen.getByRole('alert')).toHaveTextContent('authentication service did not respond');
    });
    expect(screen.queryByText('Verifying PharmaSafe Session Security...')).not.toBeInTheDocument();
  });

  it('renders login page with username, password, and required indicators when unauthenticated', async () => {
    // Mock /api/auth/csrf and /api/auth/me as 401 unauthenticated
    const mockFetch = vi.fn().mockImplementation((url: string) => {
      if (url.includes('/api/auth/csrf')) {
        return Promise.resolve({
          ok: true,
          json: async () => ({ token: 'mock-csrf', headerName: 'X-XSRF-TOKEN', parameterName: '_csrf' })
        });
      }
      return Promise.resolve({ ok: false, status: 401 });
    });
    vi.stubGlobal('fetch', mockFetch);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Sign in to PharmaSafe' })).toBeInTheDocument();
    });

    expect(screen.getByLabelText(/Username/i)).toBeInTheDocument();
    expect(screen.getByLabelText(/^Password/i)).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Log In to PharmaSafe/i })).toBeInTheDocument();
  });

  it('validates required fields on empty submit', async () => {
    const mockFetch = vi.fn().mockResolvedValue({ ok: false, status: 401 });
    vi.stubGlobal('fetch', mockFetch);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByRole('button', { name: /Log In to PharmaSafe/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Log In to PharmaSafe/i }));

    expect(screen.getByText('Username is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();
  });

  it('toggles password visibility with show/hide control', async () => {
    const mockFetch = vi.fn().mockResolvedValue({ ok: false, status: 401 });
    vi.stubGlobal('fetch', mockFetch);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByLabelText(/^Password/i)).toBeInTheDocument();
    });

    const passwordInput = screen.getByLabelText(/^Password/i) as HTMLInputElement;
    expect(passwordInput.type).toBe('password');

    const toggleButton = screen.getByRole('button', { name: /Show password/i });
    fireEvent.click(toggleButton);

    expect(passwordInput.type).toBe('text');

    fireEvent.click(screen.getByRole('button', { name: /Hide password/i }));
    expect(passwordInput.type).toBe('password');
  });

  it('displays invalid credentials alert on 401 response', async () => {
    const mockFetch = vi.fn().mockImplementation((url: string, options?: RequestInit) => {
      if (url.includes('/api/auth/me') || url.includes('/api/auth/csrf')) {
        return Promise.resolve({ ok: false, status: 401 });
      }
      if (url.includes('/api/auth/login') && options?.method === 'POST') {
        return Promise.resolve({
          ok: false,
          status: 401,
          json: async () => ({ success: false, message: 'Invalid username or password' })
        });
      }
      return Promise.resolve({ ok: false, status: 404 });
    });
    vi.stubGlobal('fetch', mockFetch);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByLabelText(/Username/i)).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Username/i), { target: { value: 'testuser' } });
    fireEvent.change(screen.getByLabelText(/^Password/i), { target: { value: 'WrongPass' } });
    fireEvent.click(screen.getByRole('button', { name: /Log In to PharmaSafe/i }));

    await waitFor(() => {
      expect(screen.getByText('Authentication Failure')).toBeInTheDocument();
      expect(screen.getByText('Invalid username or password')).toBeInTheDocument();
    });
  });

  it('displays backend connection failure alert with retry button when login times out or fails network', async () => {
    let attempts = 0;
    const mockFetch = vi.fn().mockImplementation((url: string, options?: RequestInit) => {
      if (url.includes('/api/auth/me') || url.includes('/api/auth/csrf')) {
        return Promise.resolve({ ok: false, status: 401 });
      }
      if (url.includes('/api/auth/login') && options?.method === 'POST') {
        attempts++;
        if (attempts === 1) {
          return Promise.reject(new TypeError('Failed to fetch'));
        }
        return Promise.resolve({
          ok: false,
          status: 401,
          json: async () => ({ success: false, message: 'Invalid username or password' })
        });
      }
      return Promise.resolve({ ok: false, status: 404 });
    });
    vi.stubGlobal('fetch', mockFetch);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByLabelText(/Username/i)).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Username/i), { target: { value: 'testuser' } });
    fireEvent.change(screen.getByLabelText(/^Password/i), { target: { value: 'Pass123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Log In to PharmaSafe/i }));

    await waitFor(() => {
      expect(screen.getByText(/Unable to reach authentication server\. Please verify backend service\./i)).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Retry Authentication/i })).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Retry Authentication/i }));

    await waitFor(() => {
      expect(attempts).toBe(2);
      expect(screen.getByText('Invalid username or password')).toBeInTheDocument();
    });
  });

  it('displays locked account warning when account lockout is returned', async () => {
    const mockFetch = vi.fn().mockImplementation((url: string, options?: RequestInit) => {
      if (url.includes('/api/auth/me') || url.includes('/api/auth/csrf')) {
        return Promise.resolve({ ok: false, status: 401 });
      }
      if (url.includes('/api/auth/login') && options?.method === 'POST') {
        return Promise.resolve({
          ok: false,
          status: 423,
          json: async () => ({
            success: false,
            message: 'Account has been locked due to 3 consecutive failed login attempts. Please contact an administrator.'
          })
        });
      }
      return Promise.resolve({ ok: false, status: 404 });
    });
    vi.stubGlobal('fetch', mockFetch);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByLabelText(/Username/i)).toBeInTheDocument();
    });

    fireEvent.change(screen.getByLabelText(/Username/i), { target: { value: 'lockeduser' } });
    fireEvent.change(screen.getByLabelText(/^Password/i), { target: { value: 'AnyPass' } });
    fireEvent.click(screen.getByRole('button', { name: /Log In to PharmaSafe/i }));

    await waitFor(() => {
      expect(screen.getByText('Account Locked')).toBeInTheDocument();
      expect(screen.getByText(/3 consecutive failed login attempts/i)).toBeInTheDocument();
    });
  });

  it('navigates to dashboard on successful login and logs out cleanly', async () => {
    let isAuthenticated = false;
    let logoutAttempts = 0;

    const mockFetch = vi.fn().mockImplementation((url: string, options?: RequestInit) => {
      if (url.includes('/api/auth/csrf')) {
        return Promise.resolve({ ok: true, json: async () => ({ token: 'mock-csrf' }) });
      }
      if (url.includes('/api/auth/me')) {
        if (isAuthenticated) {
          return Promise.resolve({
            ok: true,
            json: async () => ({
              id: 1,
              username: 'sysadmin',
              role: 'ROLE_ADMIN',
              enabled: true,
              locked: false,
              createdAt: new Date().toISOString()
            })
          });
        }
        return Promise.resolve({ ok: false, status: 401 });
      }
      if (url.includes('/api/auth/login') && options?.method === 'POST') {
        isAuthenticated = true;
        return Promise.resolve({
          ok: true,
          json: async () => ({
            success: true,
            message: 'Authentication successful',
            user: {
              id: 1,
              username: 'sysadmin',
              role: 'ROLE_ADMIN',
              enabled: true,
              locked: false,
              createdAt: new Date().toISOString()
            }
          })
        });
      }
      if (url.includes('/api/admin/audit-logs')) {
        return Promise.resolve({ ok: true, json: async () => [] });
      }
      if (url.includes('/api/auth/logout') && options?.method === 'POST') {
        if (++logoutAttempts === 1) return Promise.resolve({ok:false,status:503});
        isAuthenticated = false;
        return Promise.resolve({
          ok: true,
          json: async () => ({ success: true, message: 'Logout successful' })
        });
      }
      return Promise.resolve({ ok: false, status: 404 });
    });
    vi.stubGlobal('fetch', mockFetch);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByLabelText(/Username/i)).toBeInTheDocument();
    });

    // Login
    fireEvent.change(screen.getByLabelText(/Username/i), { target: { value: 'sysadmin' } });
    fireEvent.change(screen.getByLabelText(/^Password/i), { target: { value: 'ValidPass123!' } });
    fireEvent.click(screen.getByRole('button', { name: /Log In to PharmaSafe/i }));

    // Verify navigation to dashboard
    await waitFor(() => {
      expect(screen.getByRole('navigation', { name: /navigation$/ })).toBeInTheDocument();
      expect(screen.getAllByText('SUPER ADMIN')[0]).toBeInTheDocument();
      expect(screen.getByRole('button', { name: /Log Out/i })).toBeInTheDocument();
    });

    // Logout
    fireEvent.click(screen.getByRole('button', { name: /Log Out/i }));

    fireEvent.click(await screen.findByRole('button',{name:'Retry sign out'}));
    // Verify return to login page
    await waitFor(() => {
      expect(screen.getByRole('heading', { name: 'Sign in to PharmaSafe' })).toBeInTheDocument();
    });
  });

  it('restores existing session on initial mount if authenticated', async () => {
    const mockFetch = vi.fn().mockImplementation((url: string) => {
      if (url.includes('/api/auth/csrf')) {
        return Promise.resolve({ ok: true, json: async () => ({ token: 'mock-csrf' }) });
      }
      if (url.includes('/api/auth/me')) {
        return Promise.resolve({
          ok: true,
          json: async () => ({
            id: 2,
            username: 'caseanalyst',
            role: 'ROLE_USER',
            enabled: true,
            locked: false,
            createdAt: new Date().toISOString()
          })
        });
      }
      return Promise.resolve({ ok: false, status: 404 });
    });
    vi.stubGlobal('fetch', mockFetch);

    render(<App />);

    await waitFor(() => {
      expect(screen.getByRole('navigation', { name: /navigation$/ })).toBeInTheDocument();
      expect(screen.getAllByText('caseanalyst')[0]).toBeInTheDocument();
      expect(screen.getAllByText('ROLE_USER')[0]).toBeInTheDocument();
    });
  });
 it('does not show a workspace when credentials succeed but the session cookie is unavailable',async()=>{
  vi.stubGlobal('fetch',vi.fn(async(url:string)=>url.includes('/login')?{ok:true,json:async()=>({success:true,user:{id:1,username:'admin',role:'ROLE_ADMIN'}})}:url.includes('/csrf')?{ok:true,json:async()=>({token:'token'})}:{ok:false,status:401}));
  render(<App/>);await waitFor(()=>expect(screen.getByLabelText(/Username/i)).toBeInTheDocument());
  fireEvent.change(screen.getByLabelText(/Username/i),{target:{value:'admin'}});fireEvent.change(screen.getByLabelText(/^Password/i),{target:{value:'SyntheticPassword123!'}});
  fireEvent.click(screen.getByRole('button',{name:/Log In to PharmaSafe/i}));
  await waitFor(()=>expect(screen.getByText(/browser session could not be established/i)).toBeInTheDocument());
  expect(screen.queryByRole('navigation', {name:/workspace/i})).not.toBeInTheDocument();
 });

});

it('opens an employee invitation even when a department administrator is already signed in',async()=>{
 window.history.replaceState(null,'','/#/access/ROLE_CASE_PROCESSOR/register?team=aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa');
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>({ok:true,json:async()=>url.includes('/api/auth/me')?{id:99,username:'signed-in-admin',role:'ROLE_ADMIN',enabled:true,locked:false,createdAt:new Date().toISOString()}:url.includes('/access-roles')?[{role:'ROLE_CASE_PROCESSOR',name:'Case Processor',fields:['training']}]:url.includes('/invitations/')?{teamCode:'CP-TL-001',name:'Intake Team',leadName:'Lead One',remainingSeats:4}:url.includes('/csrf')?{token:'synthetic-csrf'}:{selectionToken:'synthetic-role-selection'}})));
 render(<App/>);await screen.findByText('Intake Team · CP-TL-001');expect(screen.getByRole('heading',{name:'Case Processor registration'})).toBeVisible();expect(screen.queryByRole('navigation',{name:'Role access tabs'})).not.toBeInTheDocument();expect(screen.queryByTestId('admin-home')).not.toBeInTheDocument();
});

it('allows a signed-in placement student to switch to College Administration login',async()=>{
 window.history.replaceState(null,'','/#/login/college-administration');
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>url.includes('/auth/me')?{ok:true,json:async()=>({id:9,username:'placement-student',role:'ROLE_PLACEMENT_STUDENT'})}:url.includes('/auth/logout')?{ok:true,json:async()=>({success:true})}:{ok:true,json:async()=>({token:'test'})}));
 render(<App/>);
 await screen.findByRole('heading',{name:'Switch account'});
 fireEvent.click(screen.getByRole('button',{name:'Sign out and continue'}));
 await screen.findByRole('heading',{name:'College Administration Login'});
 expect(screen.getByLabelText(/Username/i)).toBeEnabled();
});

it('keeps the public homepage reachable during an authenticated session',async()=>{
 window.history.replaceState(null,'','/#/home');
 vi.stubGlobal('fetch',vi.fn(async(url:string)=>url.includes('/auth/me')?{ok:true,json:async()=>({id:9,username:'college-admin',role:'ROLE_COLLEGE_ADMIN'})}:{ok:true,json:async()=>({token:'test'})}));
 render(<App/>);
 await screen.findByRole('heading',{name:/Safer decisions/});
 expect(screen.getByRole('navigation',{name:'Public site'})).toBeInTheDocument();
});
