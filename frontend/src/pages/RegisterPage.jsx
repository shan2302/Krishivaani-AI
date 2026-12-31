import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff } from 'lucide-react';
import AuthLayout from '../components/AuthLayout';
import { registerUser, saveToken, saveUser } from '../services/authService';
import { useI18n } from '../i18n/LanguageContext';

function validate(name, email, password, confirmPassword, t) {
  const errors = {};
  if (!name.trim()) errors.name = t('auth.errors.nameRequired');
  else if (name.trim().length < 2) errors.name = t('auth.errors.nameMin');
  if (!email.trim()) errors.email = t('auth.errors.emailRequired');
  else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) errors.email = t('auth.errors.emailInvalid');
  if (!password) errors.password = t('auth.errors.passwordRequired');
  else if (password.length < 8) errors.password = t('auth.errors.passwordMin');
  else if (!/[A-Z]/.test(password)) errors.password = t('auth.errors.upperRequired');
  else if (!/\d/.test(password)) errors.password = t('auth.errors.numberRequired');
  if (!confirmPassword) errors.confirmPassword = t('auth.errors.confirmRequired');
  else if (password !== confirmPassword) errors.confirmPassword = t('auth.errors.passwordMismatch');
  return errors;
}

function getPasswordStrength(password, t) {
  if (!password) return { label: '', color: '', width: 0 };
  let score = 0;
  if (password.length >= 8) score++;
  if (/[A-Z]/.test(password)) score++;
  if (/\d/.test(password)) score++;
  if (/[^A-Za-z0-9]/.test(password)) score++;
  const levels = [
    { label: t('auth.strength.tooWeak'), color: '#b42318', width: 25 },
    { label: t('auth.strength.weak'), color: '#b54708', width: 50 },
    { label: t('auth.strength.good'), color: '#2e6f40', width: 75 },
    { label: t('auth.strength.strong'), color: '#1b4d34', width: 100 },
  ];
  return levels[score - 1] || levels[0];
}

export default function RegisterPage() {
  const { t } = useI18n();
  const navigate = useNavigate();
  const [form, setForm] = useState({ name: '', email: '', password: '', confirmPassword: '' });
  const [errors, setErrors] = useState({});
  const [serverError, setServerError] = useState('');
  const [loading, setLoading] = useState(false);
  const [showPassword, setShowPassword] = useState(false);
  const strength = getPasswordStrength(form.password, t);

  function handleChange(e) {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
    if (errors[name]) setErrors((prev) => ({ ...prev, [name]: '' }));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setServerError('');
    const validationErrors = validate(form.name, form.email, form.password, form.confirmPassword, t);
    if (Object.keys(validationErrors).length > 0) {
      setErrors(validationErrors);
      return;
    }
    setLoading(true);
    try {
      const data = await registerUser(form.name, form.email, form.password);
      saveToken(data.token);
      saveUser({ name: data.name, email: data.email });
      navigate('/');
    } catch (err) {
      setServerError(err.message);
    } finally {
      setLoading(false);
    }
  }

  return (
    <AuthLayout mode="register" title={t('auth.createAccountTitle')} subtitle={t('auth.registerSubtitle')}>
      <form onSubmit={handleSubmit} noValidate>
        {serverError && (
          <div className="alert alert-danger py-2 small" role="alert">
            {serverError}
          </div>
        )}

        <div className="mb-3">
          <label htmlFor="reg-name" className="form-label fw-medium">
            {t('auth.fullName')}
          </label>
          <input
            id="reg-name"
            type="text"
            name="name"
            className={`form-control ${errors.name ? 'is-invalid' : form.name ? 'is-valid' : ''}`}
            placeholder={t('auth.fullNamePlaceholder')}
            value={form.name}
            onChange={handleChange}
            autoComplete="name"
          />
          {errors.name && <div className="invalid-feedback">{errors.name}</div>}
        </div>

        <div className="mb-3">
          <label htmlFor="reg-email" className="form-label fw-medium">
            {t('auth.emailAddress')}
          </label>
          <input
            id="reg-email"
            type="email"
            name="email"
            className={`form-control ${errors.email ? 'is-invalid' : form.email ? 'is-valid' : ''}`}
            placeholder={t('auth.emailPlaceholder')}
            value={form.email}
            onChange={handleChange}
            autoComplete="email"
          />
          {errors.email && <div className="invalid-feedback">{errors.email}</div>}
        </div>

        <div className="mb-3">
          <label htmlFor="reg-password" className="form-label fw-medium">
            {t('auth.password')}
          </label>
          <div className="input-group">
            <input
              id="reg-password"
              name="password"
              type={showPassword ? 'text' : 'password'}
              className={`form-control ${errors.password ? 'is-invalid' : ''}`}
              placeholder={t('auth.passwordMinPlaceholder')}
              value={form.password}
              onChange={handleChange}
              autoComplete="new-password"
            />
            <button
              type="button"
              className="btn btn-outline-secondary d-inline-flex align-items-center"
              onClick={() => setShowPassword((v) => !v)}
              aria-label={showPassword ? t('auth.hidePassword') : t('auth.showPassword')}
            >
              {showPassword ? <EyeOff size={16} strokeWidth={1.75} /> : <Eye size={16} strokeWidth={1.75} />}
            </button>
            {errors.password && <div className="invalid-feedback">{errors.password}</div>}
          </div>
          {form.password && (
            <div className="mt-2">
              <div className="progress" style={{ height: 4 }}>
                <div
                  className="progress-bar"
                  style={{
                    width: `${strength.width}%`,
                    backgroundColor: strength.color,
                    transition: 'width 160ms var(--kv-ease-out)',
                  }}
                />
              </div>
              <small style={{ color: strength.color }}>{strength.label}</small>
            </div>
          )}
        </div>

        <div className="mb-4">
          <label htmlFor="reg-confirm" className="form-label fw-medium">
            {t('auth.confirmPassword')}
          </label>
          <input
            id="reg-confirm"
            type="password"
            name="confirmPassword"
            className={`form-control ${
              errors.confirmPassword ? 'is-invalid' : form.confirmPassword && !errors.confirmPassword ? 'is-valid' : ''
            }`}
            placeholder={t('auth.confirmPasswordPlaceholder')}
            value={form.confirmPassword}
            onChange={handleChange}
            autoComplete="new-password"
          />
          {errors.confirmPassword && <div className="invalid-feedback">{errors.confirmPassword}</div>}
        </div>

        <button type="submit" className="kv-btn-primary w-100" disabled={loading}>
          {loading ? (
            <>
              <span className="spinner-border spinner-border-sm" role="status" aria-hidden="true" />
              <span>{t('auth.creatingAccount')}</span>
            </>
          ) : (
            t('auth.createAccountTitle')
          )}
        </button>

        <p className="text-center text-muted mt-3 mb-0 small">
          {t('auth.alreadyHaveAccount')}{' '}
          <Link to="/login" className="fw-semibold text-decoration-none" style={{ color: 'var(--kv-accent)' }}>
            {t('auth.signInLink')}
          </Link>
        </p>
      </form>
    </AuthLayout>
  );
}
