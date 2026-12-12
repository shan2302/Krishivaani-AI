import { AlertCircle, RotateCcw } from 'lucide-react';
import { useI18n } from '../i18n/LanguageContext';
import './ErrorState.css';

function ErrorState({ message, onRetry }) {
  const { t } = useI18n();

  return (
    <div className="kv-error" role="alert">
      <div className="kv-error-icon" aria-hidden="true">
        <AlertCircle size={18} strokeWidth={2} />
      </div>

      <div className="kv-error-content">
        <strong>{t('error.title')}</strong>
        <p>{message || t('error.generic')}</p>

        {onRetry && (
          <button type="button" className="kv-retry-button" onClick={onRetry}>
            <RotateCcw size={14} strokeWidth={2} aria-hidden="true" />
            <span>{t('error.tryAgain')}</span>
          </button>
        )}
      </div>
    </div>
  );
}

export default ErrorState;
