import { Link } from 'react-router-dom';
import { KrishiVaaniLogo } from './KrishiVaaniLogo';
import LanguageSwitcher from './LanguageSwitcher';
import { useI18n } from '../i18n/LanguageContext';

export default function AuthLayout({ mode = 'login', title, subtitle, children }) {
  const { t } = useI18n();
  const isLogin = mode === 'login';

  return (
    <main className="kv-auth-shell">
      <div className="kv-auth-lang">
        <LanguageSwitcher />
      </div>
      <section className="kv-auth-card" aria-label={title}>
        <div className="kv-auth-brand">
          <div className="kv-auth-logo">
            <KrishiVaaniLogo height={36} />
          </div>
          <nav className="kv-auth-tabs" aria-label="Authentication mode">
            <Link
              to="/login"
              className={`kv-auth-tab ${isLogin ? 'is-active' : ''}`}
              aria-current={isLogin ? 'page' : undefined}
            >
              {t('auth.signIn')}
            </Link>
            <Link
              to="/signup"
              className={`kv-auth-tab ${!isLogin ? 'is-active' : ''}`}
              aria-current={!isLogin ? 'page' : undefined}
            >
              {t('auth.createAccountTitle')}
            </Link>
          </nav>
          <h1 className="kv-auth-title">{title}</h1>
          <p className="kv-auth-subtitle">{subtitle}</p>
        </div>
        {children}
      </section>
    </main>
  );
}
