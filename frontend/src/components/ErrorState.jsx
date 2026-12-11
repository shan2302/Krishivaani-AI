import { AlertCircle, RotateCcw } from 'lucide-react';
import './ErrorState.css';

function ErrorState({ message, onRetry }) {
  return (
    <div className="kv-error" role="alert">
      <div className="kv-error-icon" aria-hidden="true">
        <AlertCircle size={18} strokeWidth={2} />
      </div>

      <div className="kv-error-content">
        <strong>Could not get a response</strong>
        <p>{message || 'Something went wrong. Please try again.'}</p>

        {onRetry && (
          <button type="button" className="kv-retry-button" onClick={onRetry}>
            <RotateCcw size={14} strokeWidth={2} aria-hidden="true" />
            <span>Try again</span>
          </button>
        )}
      </div>
    </div>
  );
}

export default ErrorState;
