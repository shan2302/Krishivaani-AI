import { useEffect, useRef, useState } from 'react';
import { ActionBarPrimitive, MessagePrimitive, useAuiState } from '@assistant-ui/react';
import { Check, Copy, Square, Star, Volume2 } from 'lucide-react';
import SourceList from './SourceList';
import { useChatActions } from './ChatActionsContext';
import { detectLanguage, synthesizeSpeech } from '../services/chatService';
import { useI18n } from '../i18n/LanguageContext';

function renderInline(text) {
  if (!text) return null;
  const parts = text.split(/(\*\*.*?\*\*)/g);
  return parts.map((part, index) => {
    if (part.startsWith('**') && part.endsWith('**') && part.length > 4) {
      return <strong key={index}>{part.slice(2, -2)}</strong>;
    }
    return part;
  });
}

function formatMessage(content) {
  if (!content) return null;

  const lines = content.split('\n');
  return lines.map((line, index) => {
    const trimmed = line.trim();

    if (trimmed.startsWith('### ')) {
      return (
        <h4 key={index} className="kv-md-h4">
          {renderInline(trimmed.slice(4))}
        </h4>
      );
    }
    if (trimmed.startsWith('## ')) {
      return (
        <h3 key={index} className="kv-md-h3">
          {renderInline(trimmed.slice(3))}
        </h3>
      );
    }
    if (trimmed.startsWith('# ')) {
      return (
        <h2 key={index} className="kv-md-h2">
          {renderInline(trimmed.slice(2))}
        </h2>
      );
    }

    if (trimmed.startsWith('• ') || trimmed.startsWith('- ') || trimmed.startsWith('* ')) {
      const bulletText = trimmed.replace(/^[•\-*]\s*/, '');
      return (
        <div key={index} className="kv-md-list-row">
          <span className="kv-md-bullet" aria-hidden="true">
            •
          </span>
          <span>{renderInline(bulletText)}</span>
        </div>
      );
    }

    const numberedMatch = trimmed.match(/^(\d+\.)\s+(.+)$/);
    if (numberedMatch) {
      return (
        <div key={index} className="kv-md-list-row">
          <span className="kv-md-num kv-tabular">{numberedMatch[1]}</span>
          <span>{renderInline(numberedMatch[2])}</span>
        </div>
      );
    }

    if (!trimmed) {
      return <div key={index} className="kv-md-spacer" />;
    }

    return (
      <div key={index} className="kv-md-para">
        {renderInline(line)}
      </div>
    );
  });
}

function AssistantMarkdownText({ text }) {
  return (
    <div className="kv-md-body" dir="auto">
      {formatMessage(text)}
    </div>
  );
}

function mapSpeechLocale(lang) {
  if (lang === 'hi') return 'hi-IN';
  if (lang === 'kn') return 'kn-IN';
  return 'en-IN';
}

export function UserMessage() {
  const { t } = useI18n();
  const custom = useAuiState((s) => s.message.metadata?.custom);
  const time = custom?.time;

  return (
    <MessagePrimitive.Root className="chat-message user-message">
      <div className="message-avatar" aria-hidden="true">
        {t('message.you')}
      </div>
      <div className="message-content">
        <div className="message-sender">{t('message.you')}</div>
        <div className="message-bubble" dir="auto">
          <MessagePrimitive.Parts />
        </div>
        {time && <small className="message-time kv-tabular">{time}</small>}
      </div>
    </MessagePrimitive.Root>
  );
}

export function AssistantMessage() {
  const { t } = useI18n();
  const custom = useAuiState((s) => s.message.metadata?.custom);
  const isCopied = useAuiState((s) => s.message.isCopied);
  const contentParts = useAuiState((s) => s.message.content);
  const { onEvaluate } = useChatActions();

  const sources = Array.isArray(custom?.sources) ? custom.sources : [];
  const time = custom?.time;
  const answerText = Array.isArray(contentParts)
    ? contentParts
        .filter((part) => part.type === 'text')
        .map((part) => part.text || '')
        .join('\n')
    : '';
  const detectedLang = custom?.language || detectLanguage(answerText);

  const [speaking, setSpeaking] = useState(false);
  const [loadingAudio, setLoadingAudio] = useState(false);
  const [ttsNotice, setTtsNotice] = useState('');
  const audioRef = useRef(null);
  const objectUrlRef = useRef(null);

  const stopPlayback = () => {
    if (audioRef.current) {
      audioRef.current.pause();
      audioRef.current = null;
    }
    if (objectUrlRef.current) {
      URL.revokeObjectURL(objectUrlRef.current);
      objectUrlRef.current = null;
    }
    if (typeof window !== 'undefined' && 'speechSynthesis' in window) {
      window.speechSynthesis.cancel();
    }
    setSpeaking(false);
  };

  useEffect(() => stopPlayback, []);

  async function handleToggleSpeak() {
    if (speaking) {
      stopPlayback();
      return;
    }
    if (!answerText.trim()) return;

    setTtsNotice('');
    setLoadingAudio(true);
    try {
      const blob = await synthesizeSpeech(answerText, detectedLang);
      if (blob && blob.size > 0 && typeof Audio !== 'undefined') {
        const url = URL.createObjectURL(blob);
        objectUrlRef.current = url;
        const audio = new Audio(url);
        audioRef.current = audio;
        audio.onended = () => stopPlayback();
        audio.onerror = () => {
          stopPlayback();
          setTtsNotice(t('message.audioFailed'));
        };
        setSpeaking(true);
        await audio.play();
        return;
      }
      throw new Error('Empty audio payload');
    } catch {
      // Fallback to browser Web Speech API when backend binary TTS isn't available
      if (typeof window !== 'undefined' && 'speechSynthesis' in window && typeof SpeechSynthesisUtterance !== 'undefined') {
        const utterance = new SpeechSynthesisUtterance(answerText);
        utterance.lang = mapSpeechLocale(detectedLang);
        utterance.onend = () => setSpeaking(false);
        utterance.onerror = () => {
          setSpeaking(false);
          setTtsNotice(t('message.speechUnavailable'));
        };
        setSpeaking(true);
        window.speechSynthesis.speak(utterance);
      } else {
        setTtsNotice(t('message.audioUnavailable'));
      }
    } finally {
      setLoadingAudio(false);
    }
  }

  return (
    <MessagePrimitive.Root className="chat-message assistant-message">
      <div className="message-avatar" aria-hidden="true">
        KV
      </div>
      <div className="message-content">
        <div className="message-header-row">
          <div className="message-sender">{t('message.assistantName')}</div>
          <ActionBarPrimitive.Root className="kv-action-bar" hideWhenRunning>
            <button
              type="button"
              className={`kv-copy-btn ${speaking ? 'is-speaking' : ''}`}
              onClick={handleToggleSpeak}
              disabled={loadingAudio}
              aria-label={speaking ? t('message.stopPlayback') : t('message.listenAnswer')}
              title={
                speaking
                  ? t('message.stopPlayback')
                  : loadingAudio
                    ? t('message.generatingAudio')
                    : t('message.listen')
              }
            >
              {speaking ? (
                <>
                  <Square size={12} strokeWidth={2} aria-hidden="true" />
                  <span>{t('message.stop')}</span>
                </>
              ) : (
                <>
                  <Volume2 size={13} strokeWidth={1.75} aria-hidden="true" />
                  <span>{loadingAudio ? t('message.loadingAudio') : t('message.listen')}</span>
                </>
              )}
            </button>

            {onEvaluate && (
              <button
                type="button"
                className="kv-copy-btn"
                onClick={() =>
                  onEvaluate({
                    questionId: custom?.questionId || null,
                    query: custom?.query || '',
                    answer: answerText,
                    language: detectedLang,
                  })
                }
                aria-label={t('message.rateAnswer')}
                title={t('message.evaluateResponse')}
              >
                <Star size={13} strokeWidth={1.75} aria-hidden="true" />
                <span>{t('message.rate')}</span>
              </button>
            )}

            <ActionBarPrimitive.Copy
              className="kv-copy-btn"
              copiedDuration={1800}
              aria-label={isCopied ? t('message.copiedAnswer') : t('message.copyAnswer')}
              title={isCopied ? t('message.copied') : t('message.copyAnswer')}
            >
              {isCopied ? (
                <>
                  <Check size={13} strokeWidth={2} aria-hidden="true" />
                  <span>{t('message.copied')}</span>
                </>
              ) : (
                <>
                  <Copy size={13} strokeWidth={1.75} aria-hidden="true" />
                  <span>{t('message.copy')}</span>
                </>
              )}
            </ActionBarPrimitive.Copy>
          </ActionBarPrimitive.Root>
        </div>

        <div className="message-bubble" dir="auto">
          <MessagePrimitive.Parts components={{ Text: AssistantMarkdownText }} />
        </div>

        {ttsNotice && <small className="kv-tts-notice">{ttsNotice}</small>}

        <SourceList sources={sources} />

        {time && <small className="message-time kv-tabular">{time}</small>}
      </div>
    </MessagePrimitive.Root>
  );
}

function Message({ message }) {
  const { t } = useI18n();
  const isUser = message.role === 'user';

  return (
    <div className={`chat-message ${isUser ? 'user-message' : 'assistant-message'}`}>
      <div className="message-avatar" aria-hidden="true">
        {isUser ? t('message.you') : 'KV'}
      </div>

      <div className="message-content">
        <div className="message-sender">
          {isUser ? t('message.you') : t('message.assistantName')}
        </div>

        <div className="message-bubble" dir="auto">
          {formatMessage(message.content)}
        </div>

        {!isUser && <SourceList sources={message.sources} />}

        {message.time && <small className="message-time kv-tabular">{message.time}</small>}
      </div>
    </div>
  );
}

export default Message;
