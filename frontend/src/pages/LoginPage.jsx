import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff } from 'lucide-react';
import { loginUser, saveToken, saveUser } from '../services/authService';
import AuthLayout from '../components/AuthLayout';
import { useI18n } from '../i18n/LanguageContext';

function validate(email, password, t) {
  const errors = {};
  if (!email.trim()) errors.email = t('auth.errors.emailRequired');
  else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) errors.email = t('auth.errors.emailInvalid');
  if (!password) errors.password = t('auth.errors.passwordRequired');
  else if (password.length < 8) errors.password = t('auth.errors.passwordMin');
  return errors;
}

export default function LoginPage() {
  const { t } = useI18n();
  const navigate = useNavigate();
  const [form, setForm] = useState({ email: '', password: '' });
  const [errors, setErrors] = useState({});
  const [serverError, setServerError] = useState('');
  const [loading, setLoading] = useState(false);
  const [showPassword, setShowPassword] = useState(false);

  function handleChange(e) {
    const { name, value } = e.target;
    setForm((prev) => ({ ...prev, [name]: value }));
    if (errors[name]) setErrors((prev) => ({ ...prev, [name]: '' }));
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setServerError('');
    const validationErrors = validate(form.email, form.password, t);
    if (Object.keys(validationErrors).length > 0) {
      setErrors(validationErrors);
      return;
    }
    setLoading(true);
    try {
      const data = await loginUser(form.email, form.password);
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
    <AuthLayout mode="login" title={t('auth.welcomeBack')} subtitle={t('auth.signInSubtitle')}>
      <form onSubmit={handleSubmit} noValidate>
        {serverError && (
          <div className="alert alert-danger py-2 small" role="alert">
            {serverError}
          </div>
        )}

        <div className="mb-3">
          <label htmlFor="login-email" className="form-label fw-medium">
            {t('auth.emailAddress')}
          </label>
          <input
            id="login-email"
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

        <div className="mb-4">
          <label htmlFor="login-password" className="form-label fw-medium">
            {t('auth.password')}
          </label>
          <div className="input-group">
            <input
              id="login-password"
              name="password"
              type={showPassword ? 'text' : 'password'}
              className={`form-control ${errors.password ? 'is-invalid' : ''}`}
              placeholder={t('auth.passwordPlaceholder')}
              value={form.password}
              onChange={handleChange}
              autoComplete="current-password"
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
        </div>

        <button type="submit" className="kv-btn-primary w-100" disabled={loading}>
          {loading ? (
            <>
              <span className="spinner-border spinner-border-sm" role="status" aria-hidden="true" />
              <span>{t('auth.signingIn')}</span>
            </>
          ) : (
            t('auth.signIn')
          )}
        </button>

        <p className="text-center text-muted mt-3 mb-0 small">
          {t('auth.needAccount')}{' '}
          <Link to="/register" className="fw-semibold text-decoration-none" style={{ color: 'var(--kv-accent)' }}>
            {t('auth.createAccountLink')}
          </Link>
        </p>
      </form>
    </AuthLayout>
  );
}
