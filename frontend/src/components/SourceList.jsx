import { useMemo, useState } from 'react';
import { ChevronDown, ChevronRight, FileText } from 'lucide-react';
import SourceCard from './SourceCard';
import { useI18n } from '../i18n/LanguageContext';
import './SourceCard.css';

function SourceList({ sources, defaultExpanded = true, checkedDate = null }) {
  const { t, locale } = useI18n();
  const [expanded, setExpanded] = useState(defaultExpanded);

  const uniqueMeta = useMemo(() => {
    if (!Array.isArray(sources)) return { titles: [], langs: [] };
    const titles = [];
    const langs = [];
    for (const s of sources) {
      if (!s) continue;
      const title = s.title || t('sources.fallbackTitle');
      if (!titles.includes(title)) titles.push(title);
      if (s.language) {
        const up = String(s.language).toUpperCase();
        if (!langs.includes(up)) langs.push(up);
      }
    }
    return { titles, langs };
  }, [sources, t]);

  if (!Array.isArray(sources) || sources.length === 0) {
    return null;
  }

  const formattedChecked =
    checkedDate ||
    new Date('2026-12-31T00:00:00').toLocaleDateString(locale || 'en-IN', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
    });

  return (
    <section className="kv-sources" aria-label={t('sources.aria')}>
      <div className="kv-sources-inline-bar">
        {!expanded ? (
          <div className="kv-sources-inline-meta">
            <FileText size={13} strokeWidth={1.75} aria-hidden="true" className="kv-sources-inline-icon" />
            <span className="kv-sources-inline-prefix">{t('sources.inlinePrefix')}</span>
            {uniqueMeta.titles.map((title) => (
              <span key={title} className="kv-sources-inline-title">
                {title}
              </span>
            ))}
            {uniqueMeta.langs.map((code) => (
              <span key={code} className="kv-source-badge kv-sources-inline-lang">
                {code}
              </span>
            ))}
            <span className="kv-sources-checked kv-tabular">
              {t('sources.checkedOn', { date: formattedChecked })}
            </span>
          </div>
        ) : (
          <div className="kv-sources-inline-meta">
            <FileText size={13} strokeWidth={1.75} aria-hidden="true" className="kv-sources-inline-icon" />
            <span className="kv-sources-checked kv-tabular">
              {t('sources.checkedOn', { date: formattedChecked })}
            </span>
          </div>
        )}

        <button
          type="button"
          className="kv-sources-toggle"
          aria-expanded={expanded}
          onClick={() => setExpanded((prev) => !prev)}
        >
          <span className="kv-sources-toggle-label">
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
      </div>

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
