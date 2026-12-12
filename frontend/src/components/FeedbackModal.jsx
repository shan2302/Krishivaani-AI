import { useState } from 'react';
import { X } from 'lucide-react';
import { detectLanguage, submitEvaluationFeedback } from '../services/chatService';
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
      setError('Both question and response text are required to record an evaluation.');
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
      setSuccessMsg('Evaluation feedback recorded. Thank you for helping evaluate KrishiVaani AI.');
    } catch (err) {
      setError(err.message || 'Unable to submit evaluation feedback.');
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
            <h2 id="kv-fb-title">Evaluate AI Response</h2>
            <p>Rate agricultural accuracy, relevance, language fluency, and grounding.</p>
          </div>
          <button
            type="button"
            className="kv-fb-close"
            aria-label="Close evaluation form"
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
              Farmer Question
            </label>
            <textarea
              id="kv-fb-query"
              rows={2}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Enter the agricultural question evaluated..."
              required
            />
          </div>

          <div className="kv-fb-field">
            <label htmlFor="kv-fb-answer" className="kv-fb-label">
              AI Response
            </label>
            <textarea
              id="kv-fb-answer"
              rows={3}
              value={answer}
              onChange={(e) => setAnswer(e.target.value)}
              placeholder="Enter or review the generated response..."
              required
            />
          </div>

          <div className="kv-fb-row">
            <div className="kv-fb-field">
              <label htmlFor="kv-fb-lang" className="kv-fb-label">
                Language
              </label>
              <select
                id="kv-fb-lang"
                value={language}
                onChange={(e) => setLanguage(e.target.value)}
              >
                <option value="en">English (en)</option>
                <option value="hi">Hindi (hi)</option>
                <option value="kn">Kannada (kn)</option>
              </select>
            </div>

            <div className="kv-fb-field">
              <label htmlFor="kv-fb-mode" className="kv-fb-label">
                Pipeline Mode
              </label>
              <select
                id="kv-fb-mode"
                value={experimentMode}
                onChange={(e) => setExperimentMode(e.target.value)}
              >
                <option value="RAG">RAG Grounded</option>
                <option value="LLM_ONLY">LLM-Only Baseline</option>
                <option value="VOICE_RAG">Voice RAG</option>
              </select>
            </div>
          </div>

          <div className="kv-fb-ratings-grid">
            <RatingScale
              id="kv-fb-accuracy"
              label="Agricultural Accuracy"
              value={accuracyRating}
              onChange={setAccuracyRating}
            />
            <RatingScale
              id="kv-fb-relevance"
              label="Context Relevance"
              value={relevanceRating}
              onChange={setRelevanceRating}
            />
            <RatingScale
              id="kv-fb-lang-quality"
              label="Language Quality"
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
            <span>Hallucination or unsupported agricultural claim observed</span>
          </label>

          <div className="kv-fb-field">
            <label htmlFor="kv-fb-comments" className="kv-fb-label">
              Reviewer Notes (optional)
            </label>
            <textarea
              id="kv-fb-comments"
              rows={2}
              value={comments}
              onChange={(e) => setComments(e.target.value)}
              placeholder="Note citation accuracy, terminology issues, or dialect quality..."
            />
          </div>

          <div className="kv-fb-actions">
            <button type="button" className="kv-fb-btn-secondary" onClick={onClose}>
              Close
            </button>
            <button type="submit" className="kv-btn-primary" disabled={submitting}>
              {submitting ? 'Submitting...' : 'Submit Evaluation'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
