import { Loader2 } from 'lucide-react';
import './LoadingSpinner.css';

function LoadingSpinner() {
  return (
    <div className="kv-loading" role="status" aria-live="polite">
      <Loader2 size={18} strokeWidth={2} className="kv-spinner-icon" aria-hidden="true" />
      <span>Searching agricultural advisories and drafting answer...</span>
    </div>
  );
}

export default LoadingSpinner;
