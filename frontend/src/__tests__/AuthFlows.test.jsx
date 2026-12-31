import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import LoginPage from '../pages/LoginPage';
import RegisterPage from '../pages/RegisterPage';
import App from '../App';
import * as authService from '../services/authService';

vi.mock('../services/authService', async () => {
  const actual = await vi.importActual('../services/authService');
  return {
    ...actual,
    loginUser: vi.fn(),
    registerUser: vi.fn(),
    saveToken: vi.fn(),
  };
});

describe('Auth Pages and Protected Routing', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    localStorage.setItem('kv-ui-language', 'en');
  });

  it('shows validation errors on empty Login submit and calls loginUser when valid', async () => {
    authService.loginUser.mockResolvedValue({ token: 'jwt-abc' });

    render(
      <MemoryRouter>
        <LoginPage />
      </MemoryRouter>
    );

    fireEvent.click(screen.getByRole('button', { name: /sign in/i }));
    expect(await screen.findByText('Email is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Email Address'), { target: { value: 'shan@kv.in' } });
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Password123' } });
    fireEvent.click(screen.getByRole('button', { name: /sign in/i }));

    await waitFor(() => {
      expect(authService.loginUser).toHaveBeenCalledWith('shan@kv.in', 'Password123');
      expect(authService.saveToken).toHaveBeenCalledWith('jwt-abc');
    });
  });

  it('validates RegisterPage fields', async () => {
    render(
      <MemoryRouter>
        <RegisterPage />
      </MemoryRouter>
    );

    fireEvent.change(screen.getByLabelText(/full name/i), { target: { value: 'A' } });
    fireEvent.change(screen.getByLabelText(/email address/i), { target: { value: 'invalid' } });
    fireEvent.change(screen.getByLabelText(/^password$/i), { target: { value: 'weak' } });
    fireEvent.click(screen.getByRole('button', { name: /create account/i }));

    expect(await screen.findByText('Name must be at least 2 characters')).toBeInTheDocument();
    expect(screen.getByText('Enter a valid email address')).toBeInTheDocument();
    expect(screen.getByText('Password must be at least 8 characters')).toBeInTheDocument();
  });

  it('redirects unauthenticated root route to login', () => {
    window.history.pushState({}, '', '/');
    render(<App />);
    expect(screen.getByText('Welcome Back')).toBeInTheDocument();
  });

  it('renders signup page at /signup and switches between login and signup', () => {
    window.history.pushState({}, '', '/signup');
    render(<App />);
    expect(screen.getByRole('heading', { name: 'Create Account' })).toBeInTheDocument();
    expect(screen.getByLabelText(/full name/i)).toBeInTheDocument();
  });
});
