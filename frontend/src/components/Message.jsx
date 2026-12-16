import { useEffect, useRef, useState } from 'react';
import { ActionBarPrimitive, MessagePrimitive, useAuiState } from '@assistant-ui/react';
import { Check, Copy, Square, Star, Volume2 } from 'lucide-react';
import SourceList from './SourceList';
import { useChatActions } from './ChatActionsContext';
import { detectLanguage, synthesizeSpeech } from '../services/chatService';
import { useI18n } from '../i18n/LanguageContext';

function renderInline(text, keyPrefix = 'in') {
  if (!text) return null;
  const tokenPattern = /(<br\s*\/?>|\*\*[^*]+\*\*|\*[^*\n]+\*|`[^`\n]+`|\[[^\]]+\]\((https?:\/\/[^\s)]+)\))/gi;
  const nodes = [];
  let lastIndex = 0;
  let match;
  let partIdx = 0;

  while ((match = tokenPattern.exec(text)) !== null) {
    if (match.index > lastIndex) {
      nodes.push(text.slice(lastIndex, match.index));
    }
    const token = match[0];
    const key = `${keyPrefix}-${partIdx++}`;

    if (/^<br\s*\/?>$/i.test(token)) {
      nodes.push(<br key={key} />);
    } else if (token.startsWith('**') && token.endsWith('**') && token.length > 4) {
      nodes.push(
        <strong key={key} className="kv-md-strong">
          {token.slice(2, -2)}
        </strong>
      );
    } else if (token.startsWith('*') && token.endsWith('*') && token.length > 2) {
      nodes.push(
        <em key={key} className="kv-md-em">
          {token.slice(1, -1)}
        </em>
      );
    } else if (token.startsWith('`') && token.endsWith('`') && token.length > 2) {
      nodes.push(
        <code key={key} className="kv-md-code">
          {token.slice(1, -1)}
        </code>
      );
    } else if (token.startsWith('[')) {
      const linkMatch = token.match(/^\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)$/);
      if (linkMatch) {
        nodes.push(
          <a
            key={key}
            href={linkMatch[2]}
            target="_blank"
            rel="noopener noreferrer"
            className="kv-md-link"
          >
            {linkMatch[1]}
          </a>
        );
      } else {
        nodes.push(token);
      }
    } else {
      nodes.push(token);
    }
    lastIndex = tokenPattern.lastIndex;
  }

  if (lastIndex < text.length) {
    nodes.push(text.slice(lastIndex));
  }
  return nodes;
}

function isTableDivider(line) {
  return /^\s*\|?(\s*:?-+:?\s*\|)+\s*:?-+:?\s*\|?\s*$/.test(line);
}

function splitTableRow(line) {
  const trimmed = line.trim().replace(/^\|/, '').replace(/\|$/, '');
  return trimmed.split('|').map((cell) => cell.trim());
}

function isNoticeLine(trimmed) {
  return /^(?:⚠️?\s*)?(note|warning|caution|important|precaution|tip|सावधानी|चेतावनी|नोट|ಎಚ್ಚರಿಕೆ|ಸೂಚನೆ)\s*[:：]/i.test(
    trimmed
  );
}

function formatMessage(content) {
  if (!content) return null;

  const lines = String(content).replace(/\r\n/g, '\n').split('\n');
  const blocks = [];
  let i = 0;

  while (i < lines.length) {
    const rawLine = lines[i];
    const trimmed = rawLine.trim();

    if (!trimmed) {
      i += 1;
      continue;
    }

    // Fenced code blocks
    if (trimmed.startsWith('```')) {
      const codeLines = [];
      i += 1;
      while (i < lines.length && !lines[i].trim().startsWith('```')) {
        codeLines.push(lines[i]);
        i += 1;
      }
      if (i < lines.length) i += 1;
      blocks.push(
        <pre key={`code-${i}`} className="kv-md-pre">
          <code>{codeLines.join('\n')}</code>
        </pre>
      );
      continue;
    }

    // Horizontal rule
    if (/^(-{3,}|\*{3,}|_{3,})$/.test(trimmed)) {
      blocks.push(<hr key={`hr-${i}`} className="kv-md-hr" />);
      i += 1;
      continue;
    }

    // Markdown table (header + divider + body rows)
    if (
      trimmed.includes('|') &&
      i + 1 < lines.length &&
      isTableDivider(lines[i + 1])
    ) {
      const headers = splitTableRow(trimmed);
      i += 2;
      const bodyRows = [];
      while (i < lines.length && lines[i].trim().includes('|') && lines[i].trim() !== '') {
        bodyRows.push(splitTableRow(lines[i]));
        i += 1;
      }
      blocks.push(
        <div key={`tbl-${i}`} className="kv-md-table-wrap">
          <table className="kv-md-table">
            <thead>
              <tr>
                {headers.map((h, hIdx) => (
                  <th key={hIdx}>{renderInline(h, `th-${i}-${hIdx}`)}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {bodyRows.map((row, rIdx) => (
                <tr key={rIdx}>
                  {headers.map((_, cIdx) => (
                    <td key={cIdx}>{renderInline(row[cIdx] || '', `td-${i}-${rIdx}-${cIdx}`)}</td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      );
      continue;
    }

    // Headings (#, ##, ###, ####)
    const headingMatch = trimmed.match(/^(#{1,4})\s+(.+)$/);
    if (headingMatch) {
      const level = headingMatch[1].length;
      const text = headingMatch[2];
      const cls =
        level === 1 ? 'kv-md-h2' : level === 2 ? 'kv-md-h3' : 'kv-md-h4';
      const Tag = level === 1 ? 'h2' : level === 2 ? 'h3' : 'h4';
      blocks.push(
        <Tag key={`h-${i}`} className={cls}>
          {renderInline(text, `h-${i}`)}
        </Tag>
      );
      i += 1;
      continue;
    }

    // Standalone bold subheading line like "**Dosage & Timing:**"
    const boldHeadingMatch = trimmed.match(/^\*\*([^*]{2,80}?):?\*\*$/);
    if (boldHeadingMatch) {
      blocks.push(
        <h4 key={`bh-${i}`} className="kv-md-h4 kv-md-subheading">
          {boldHeadingMatch[1]}
        </h4>
      );
      i += 1;
      continue;
    }

    // Blockquotes (multi-line > ...)
    if (trimmed.startsWith('>')) {
      const quoteLines = [];
      while (i < lines.length && lines[i].trim().startsWith('>')) {
        quoteLines.push(lines[i].trim().replace(/^>\s?/, ''));
        i += 1;
      }
      const joined = quoteLines.join('\n').trim();
      blocks.push(
        <blockquote key={`bq-${i}`} className="kv-md-callout">
          {quoteLines.map((ql, qIdx) => (
            <div key={qIdx} className="kv-md-callout-line">
              {renderInline(ql, `bq-${i}-${qIdx}`)}
            </div>
          ))}
        </blockquote>
      );
      void joined;
      continue;
    }

    // Caution / Warning / Tip single-line callouts
    if (isNoticeLine(trimmed)) {
      blocks.push(
        <div key={`note-${i}`} className="kv-md-callout">
          <div className="kv-md-callout-line">{renderInline(trimmed, `note-${i}`)}</div>
        </div>
      );
      i += 1;
      continue;
    }

    // Consecutive unordered/ordered list group
    const listMatch = rawLine.match(/^(\s*)([•\-*]|\d+[.)])\s+(.+)$/);
    if (listMatch) {
      const items = [];
      while (i < lines.length) {
        const m = lines[i].match(/^(\s*)([•\-*]|\d+[.)])\s+(.+)$/);
        if (!m) break;
        const indentSpaces = m[1].replace(/\t/g, '  ').length;
        const depth = Math.min(2, Math.floor(indentSpaces / 2));
        const marker = m[2];
        const isNumbered = /^\d+[.)]$/.test(marker);
        items.push({
          depth,
          isNumbered,
          marker: isNumbered ? `${marker.replace(')', '.')}` : '•',
          text: m[3].trim(),
          lineIdx: i,
        });
        i += 1;
      }
      blocks.push(
        <div key={`list-${i}`} className="kv-md-list">
          {items.map((item) => (
            <div
              key={item.lineIdx}
              className={`kv-md-list-row kv-md-depth-${item.depth}`}
            >
              <span
                className={
                  item.isNumbered ? 'kv-md-num kv-tabular' : 'kv-md-bullet'
                }
                aria-hidden="true"
              >
                {item.marker}
              </span>
              <span className="kv-md-list-text">
                {renderInline(item.text, `li-${item.lineIdx}`)}
              </span>
            </div>
          ))}
        </div>
      );
      continue;
    }

    // Regular paragraph (group consecutive non-special text lines cleanly)
    const paraLines = [];
    while (i < lines.length) {
      const candidate = lines[i];
      const cTrim = candidate.trim();
      if (
        !cTrim ||
        cTrim.startsWith('```') ||
        cTrim.startsWith('>') ||
        /^(#{1,4})\s+/.test(cTrim) ||
        /^(-{3,}|\*{3,}|_{3,})$/.test(cTrim) ||
        /^\*\*([^*]{2,80}?):?\*\*$/.test(cTrim) ||
        isNoticeLine(cTrim) ||
        /^(\s*)([•\-*]|\d+[.)])\s+(.+)$/.test(candidate) ||
        (cTrim.includes('|') && i + 1 < lines.length && isTableDivider(lines[i + 1]))
      ) {
        break;
      }
      paraLines.push(cTrim);
      i += 1;
    }
    blocks.push(
      <p key={`p-${i}`} className="kv-md-para">
        {renderInline(paraLines.join(' '), `p-${i}`)}
      </p>
    );
  }

  return blocks;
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
          {isUser ? message.content : <AssistantMarkdownText text={message.content} />}
        </div>

        {!isUser && <SourceList sources={message.sources} />}

        {message.time && <small className="message-time kv-tabular">{message.time}</small>}
      </div>
    </div>
  );
}

export default Message;
