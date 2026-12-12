import { Languages } from 'lucide-react';
import { useI18n } from '../i18n/LanguageContext';
import { LANGUAGES } from '../i18n/translations';

/**
 * Compact language picker used on the sign-in / sign-up screens so the whole
 * interface (including validation messages) follows the chosen language.
 */
export default function LanguageSwitcher({ className = '' }) {
  const { language, setLanguage, t } = useI18n();

  return (
    <label className={`kv-lang-control ${className}`.trim()}>
      <Languages size={15} strokeWidth={1.75} aria-hidden="true" />
      <select
        className="kv-lang-select"
        aria-label={t('chat.responseLanguage')}
        value={language}
        onChange={(e) => setLanguage(e.target.value)}
      >
        {LANGUAGES.map((item) => (
          <option key={item.code} value={item.code} lang={item.code}>
            {item.nativeLabel}
          </option>
        ))}
      </select>
    </label>
  );
}
