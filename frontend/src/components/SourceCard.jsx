import { ArrowUpRight } from 'lucide-react';
import { useI18n } from '../i18n/LanguageContext';
import './SourceCard.css';

function isSafeHttpUrl(url) {
  if (typeof url !== 'string' || !url.trim()) return false;
  try {
    const parsed = new URL(url.trim());
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}

function SourceCard({ item, index }) {
  const { t } = useI18n();

  if (!item) return null;

  const title = item.title || t('sources.fallbackTitle');
  const publisher = item.source || t('sources.fallbackPublisher');
  const hasPage = item.page !== null && item.page !== undefined && item.page !== '';
  const hasValidUrl = isSafeHttpUrl(item.sourceUrl);
  const matchPercent =
    typeof item.score === 'number' && !Number.isNaN(item.score)
      ? Math.round(item.score * 100)
      : null;

  return (
    <article className="kv-source-card" aria-label={`${index}. ${title}`}>
      <div className="kv-source-header">
        <div className="kv-source-title-row">
          <span className="kv-source-index kv-tabular" aria-hidden="true">
            {index}
          </span>
          <h4 className="kv-source-title">{title}</h4>
        </div>

        {matchPercent !== null && (
          <span className="kv-source-score kv-tabular" title={t('sources.scoreTitle')}>
            {t('sources.match', { percent: matchPercent })}
          </span>
        )}
      </div>

      <div className="kv-source-meta">
        <span>{publisher}</span>
        {item.language && <span className="kv-source-badge">{item.language.toUpperCase()}</span>}
        {item.category && <span className="kv-source-badge">{item.category}</span>}
        {hasPage && (
          <span className="kv-source-badge kv-tabular">
            {t('sources.page', { page: item.page })}
          </span>
        )}
      </div>

      {item.excerpt && <p className="kv-source-excerpt">{item.excerpt}</p>}

      {hasValidUrl && (
        <a
          className="kv-source-link"
          href={item.sourceUrl.trim()}
          target="_blank"
          rel="noopener noreferrer"
        >
          <span>{t('sources.viewOriginal')}</span>
          <ArrowUpRight size={14} strokeWidth={1.75} aria-hidden="true" />
        </a>
      )}
    </article>
  );
}

export default SourceCard;
