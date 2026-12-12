import { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import {
  DEFAULT_LANGUAGE,
  LANGUAGES,
  LANGUAGE_STORAGE_KEY,
  getLocale,
  translate,
} from './translations';

const fallbackLanguage = DEFAULT_LANGUAGE;

const LanguageContext = createContext({
  language: fallbackLanguage,
  hasChosenLanguage: true,
  locale: getLocale(fallbackLanguage),
  setLanguage: () => {},
  t: (key, params) => translate(fallbackLanguage, key, params),
});

function readStoredLanguage() {
  if (typeof window === 'undefined' || !window.localStorage) return null;
  try {
    const stored = window.localStorage.getItem(LANGUAGE_STORAGE_KEY);
    return LANGUAGES.some((item) => item.code === stored) ? stored : null;
  } catch {
    return null;
  }
}

export function LanguageProvider({ children }) {
  const [language, setLanguageState] = useState(() => readStoredLanguage());

  const setLanguage = useCallback((next) => {
    if (!next) return;
    setLanguageState(next);
    try {
      window.localStorage.setItem(LANGUAGE_STORAGE_KEY, next);
    } catch {
      // Storage may be unavailable (private mode); the choice still applies for this session.
    }
  }, []);

  useEffect(() => {
    if (typeof document === 'undefined') return;
    document.documentElement.lang = language || fallbackLanguage;
  }, [language]);

  const value = useMemo(() => {
    const active = language || fallbackLanguage;
    return {
      language: active,
      hasChosenLanguage: Boolean(language),
      locale: getLocale(active),
      setLanguage,
      t: (key, params) => translate(active, key, params),
    };
  }, [language, setLanguage]);

  return <LanguageContext.Provider value={value}>{children}</LanguageContext.Provider>;
}

export function useI18n() {
  return useContext(LanguageContext);
}

export default LanguageContext;
