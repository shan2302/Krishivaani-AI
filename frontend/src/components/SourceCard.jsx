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
    if (!item) return null;

    const title = item.title || 'Agricultural Reference';
    const publisher = item.source || 'KrishiVaani Knowledge Base';
    const hasPage = item.page !== null && item.page !== undefined && item.page !== '';
    const hasValidUrl = isSafeHttpUrl(item.sourceUrl);
    const matchPercent =
        typeof item.score === 'number' && !Number.isNaN(item.score)
            ? Math.round(item.score * 100)
            : null;

    return (
        <article className="kv-source-card" aria-label={`Source ${index}: ${title}`}>
            <div className="kv-source-header">
                <div className="kv-source-title-row">
                    <span className="kv-source-index" aria-hidden="true">
                        {index}
                    </span>
                    <h4 className="kv-source-title">{title}</h4>
                </div>

                {matchPercent !== null && (
                    <span className="kv-source-score" title="Vector similarity score">
                        {matchPercent}% match
                    </span>
                )}
            </div>

            <div className="kv-source-meta">
                <span>{publisher}</span>
                {item.category && <span className="kv-source-badge">{item.category}</span>}
                {hasPage && <span className="kv-source-badge">Page {item.page}</span>}
            </div>

            {item.excerpt && <p className="kv-source-excerpt">{item.excerpt}</p>}

            {hasValidUrl && (
                <a
                    className="kv-source-link"
                    href={item.sourceUrl.trim()}
                    target="_blank"
                    rel="noopener noreferrer"
                >
                    View original source ↗
                </a>
            )}
        </article>
    );
}

export default SourceCard;