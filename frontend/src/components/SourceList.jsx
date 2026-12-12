import { useState } from 'react';
import { ChevronDown, ChevronRight, FileText } from 'lucide-react';
import SourceCard from './SourceCard';
import { useI18n } from '../i18n/LanguageContext';
import './SourceCard.css';

function SourceList({ sources }) {
  const { t } = useI18n();
  const [expanded, setExpanded] = useState(true);

  if (!Array.isArray(sources) || sources.length === 0) {
    return null;
  }

  return (
    <section className="kv-sources" aria-label={t('sources.aria')}>
      <button
        type="button"
        className="kv-sources-toggle"
        aria-expanded={expanded}
        onClick={() => setExpanded((prev) => !prev)}
      >
        <span className="kv-sources-toggle-label">
          <FileText size={14} strokeWidth={1.75} aria-hidden="true" />
          <span className="kv-tabular">
            {t('sources.toggleLabel', { count: sources.length })}
          </span>
        </span>
        {expanded ? (
          <ChevronDown size={15} strokeWidth={1.75} aria-hidden="true" />
        ) : (
          <ChevronRight size={15} strokeWidth={1.75} aria-hidden="true" />
        )}
      </button>

      {expanded && (
        <ol className="kv-sources-list">
          {sources.map((item, idx) => (
            <li key={item.chunkId || `${item.title || 'src'}-${idx}`}>
              <SourceCard item={item} index={idx + 1} />
            </li>
          ))}
        </ol>
      )}
    </section>
  );
}

export default SourceList;
