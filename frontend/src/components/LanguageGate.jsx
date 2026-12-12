import { Languages } from 'lucide-react';
import { useI18n } from '../i18n/LanguageContext';
import { LANGUAGES } from '../i18n/translations';
import { KrishiVaaniLogo } from './KrishiVaaniLogo';
import './LanguageGate.css';

/**
 * First-visit language chooser. Picking a language stores it and immediately
 * re-renders the whole app in that language.
 */
function LanguageGate() {
  const { t, setLanguage } = useI18n();

  return (
    <main className="kv-gate-shell">
      <section className="kv-gate-card" role="dialog" aria-modal="true" aria-labelledby="kv-gate-title">
        <div className="kv-gate-brand">
          <KrishiVaaniLogo height={38} />
        </div>

        <span className="kv-gate-eyebrow">
          <Languages size={15} strokeWidth={1.75} aria-hidden="true" />
          {t('gate.hint')}
        </span>

        <h1 id="kv-gate-title" className="kv-gate-title">
          {t('gate.title')}
        </h1>
        <p className="kv-gate-subtitle">{t('gate.subtitle')}</p>

        <div className="kv-gate-options">
          {LANGUAGES.map((item) => (
            <button
              key={item.code}
              type="button"
              className="kv-gate-option"
              lang={item.code}
              onClick={() => setLanguage(item.code)}
              aria-label={`${item.label} — ${item.nativeLabel}`}
            >
              <span className="kv-gate-code kv-tabular">{item.code.toUpperCase()}</span>
              <span className="kv-gate-option-text">
                <span className="kv-gate-native">{item.nativeLabel}</span>
                <span className="kv-gate-label">{item.label}</span>
              </span>
            </button>
          ))}
        </div>

        <p className="kv-gate-footnote">{t('gate.continue')} →</p>
      </section>
    </main>
  );
}

export default LanguageGate;
