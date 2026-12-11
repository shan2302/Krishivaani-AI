import { KrishiVaaniLogo } from './KrishiVaaniLogo';

export default function AuthLayout({ title, subtitle, children }) {
  return (
    <main className="kv-auth-shell">
      <section className="kv-auth-card" aria-label={title}>
        <div className="kv-auth-brand">
          <div className="kv-auth-logo">
            <KrishiVaaniLogo height={36} />
          </div>
          <h1 className="kv-auth-title">{title}</h1>
          <p className="kv-auth-subtitle">{subtitle}</p>
        </div>
        {children}
      </section>
    </main>
  );
}
