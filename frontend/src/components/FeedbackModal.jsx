import { useState } from 'react';
import { X } from 'lucide-react';
import { detectLanguage, submitEvaluationFeedback } from '../services/chatService';
import { useI18n } from '../i18n/LanguageContext';
import './FeedbackModal.css';

function RatingScale({ id, label, value, onChange }) {
  return (
    <div className="kv-fb-field">
      <label htmlFor={id} className="kv-fb-label">
        {label}: <strong className="kv-tabular">{value}/5</strong>
      </label>
      <div id={id} className="kv-fb-stars" role="radiogroup" aria-label={label}>
        {[1, 2, 3, 4, 5].map((score) => (
          <button
            key={score}
            type="button"
            role="radio"
            aria-checked={value === score}
            className={`kv-fb-score-btn kv-tabular ${value === score ? 'is-selected' : ''}`}
            onClick={() => onChange(score)}
          >
            {score}
          </button>
        ))}
      </div>
    </div>
  );
}

export default function FeedbackModal({ isOpen, initialData, onClose }) {
  const { t } = useI18n();
  const initQuery = initialData?.query || '';
  const initAnswer = initialData?.answer || '';
  const [query, setQuery] = useState(initQuery);
  const [answer, setAnswer] = useState(initAnswer);
  const [language, setLanguage] = useState(
    initialData?.language || detectLanguage(initAnswer || initQuery)
  );
  const [experimentMode, setExperimentMode] = useState(initialData?.experimentMode || 'RAG');
  const [accuracyRating, setAccuracyRating] = useState(5);
  const [relevanceRating, setRelevanceRating] = useState(5);
  const [languageQualityRating, setLanguageQualityRating] = useState(5);
  const [hallucinationObserved, setHallucinationObserved] = useState(false);
  const [comments, setComments] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [successMsg, setSuccessMsg] = useState('');

  if (!isOpen) return null;

  async function handleSubmit(event) {
    event.preventDefault();
    setError('');
    setSuccessMsg('');

    if (!query.trim() || !answer.trim()) {
      setError(t('feedback.required'));
      return;
    }

    setSubmitting(true);
    try {
      await submitEvaluationFeedback({
        questionId: initialData?.questionId || null,
        query: query.trim(),
        answer: answer.trim(),
        language,
        experimentMode,
        accuracyRating,
        relevanceRating,
        languageQualityRating,
        hallucinationObserved,
        comments: comments.trim(),
      });
      setSuccessMsg(t('feedback.success'));
    } catch (err) {
      setError(err.message || t('feedback.failed'));
    } finally {
      setSubmitting(false);
    }
  }

  return (
    <div
      className="kv-fb-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="kv-fb-title"
    >
      <div className="kv-fb-modal">
        <div className="kv-fb-header">
          <div>
            <h2 id="kv-fb-title">{t('feedback.title')}</h2>
            <p>{t('feedback.intro')}</p>
          </div>
          <button
            type="button"
            className="kv-fb-close"
            aria-label={t('feedback.closeForm')}
            onClick={onClose}
          >
            <X size={18} strokeWidth={1.75} />
          </button>
        </div>

        <form className="kv-fb-form" onSubmit={handleSubmit}>
          {error && (
            <div className="kv-fb-alert kv-fb-alert-error" role="alert">
              {error}
            </div>
          )}
          {successMsg && (
            <div className="kv-fb-alert kv-fb-alert-success" role="status">
              {successMsg}
            </div>
          )}

          <div className="kv-fb-field">
            <label htmlFor="kv-fb-query" className="kv-fb-label">
              {t('feedback.farmerQuestion')}
            </label>
            <textarea
              id="kv-fb-query"
              rows={2}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder={t('feedback.questionPlaceholder')}
              required
            />
          </div>

          <div className="kv-fb-field">
            <label htmlFor="kv-fb-answer" className="kv-fb-label">
              {t('feedback.aiResponse')}
            </label>
            <textarea
              id="kv-fb-answer"
              rows={3}
              value={answer}
              onChange={(e) => setAnswer(e.target.value)}
              placeholder={t('feedback.answerPlaceholder')}
              required
            />
          </div>

          <div className="kv-fb-row">
            <div className="kv-fb-field">
              <label htmlFor="kv-fb-lang" className="kv-fb-label">
                {t('feedback.language')}
              </label>
              <select
                id="kv-fb-lang"
                value={language}
                onChange={(e) => setLanguage(e.target.value)}
              >
                <option value="en">{t('feedback.optionEnglish')}</option>
                <option value="hi">{t('feedback.optionHindi')}</option>
                <option value="kn">{t('feedback.optionKannada')}</option>
              </select>
            </div>

            <div className="kv-fb-field">
              <label htmlFor="kv-fb-mode" className="kv-fb-label">
                {t('feedback.pipelineMode')}
              </label>
              <select
                id="kv-fb-mode"
                value={experimentMode}
                onChange={(e) => setExperimentMode(e.target.value)}
              >
                <option value="RAG">{t('feedback.ragGrounded')}</option>
                <option value="LLM_ONLY">{t('feedback.llmOnly')}</option>
                <option value="VOICE_RAG">{t('feedback.voiceRag')}</option>
              </select>
            </div>
          </div>

          <div className="kv-fb-ratings-grid">
            <RatingScale
              id="kv-fb-accuracy"
              label={t('feedback.accuracy')}
              value={accuracyRating}
              onChange={setAccuracyRating}
            />
            <RatingScale
              id="kv-fb-relevance"
              label={t('feedback.relevance')}
              value={relevanceRating}
              onChange={setRelevanceRating}
            />
            <RatingScale
              id="kv-fb-lang-quality"
              label={t('feedback.languageQuality')}
              value={languageQualityRating}
              onChange={setLanguageQualityRating}
            />
          </div>

          <label className="kv-fb-checkbox">
            <input
              type="checkbox"
              checked={hallucinationObserved}
              onChange={(e) => setHallucinationObserved(e.target.checked)}
            />
            <span>{t('feedback.hallucination')}</span>
          </label>

          <div className="kv-fb-field">
            <label htmlFor="kv-fb-comments" className="kv-fb-label">
              {t('feedback.notes')}
            </label>
            <textarea
              id="kv-fb-comments"
              rows={2}
              value={comments}
              onChange={(e) => setComments(e.target.value)}
              placeholder={t('feedback.notesPlaceholder')}
            />
          </div>

          <div className="kv-fb-actions">
            <button type="button" className="kv-fb-btn-secondary" onClick={onClose}>
              {t('feedback.close')}
            </button>
            <button type="submit" className="kv-btn-primary" disabled={submitting}>
              {submitting ? t('feedback.submitting') : t('feedback.submit')}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
