import { ActionBarPrimitive, MessagePrimitive, useAuiState } from '@assistant-ui/react';
import { Check, Copy } from 'lucide-react';
import SourceList from './SourceList';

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
  return <div className="kv-md-body">{formatMessage(text)}</div>;
}

export function UserMessage() {
  const custom = useAuiState((s) => s.message.metadata?.custom);
  const time = custom?.time;

  return (
    <MessagePrimitive.Root className="chat-message user-message">
      <div className="message-avatar" aria-hidden="true">
        You
      </div>
      <div className="message-content">
        <div className="message-sender">You</div>
        <div className="message-bubble">
          <MessagePrimitive.Parts />
        </div>
        {time && <small className="message-time kv-tabular">{time}</small>}
      </div>
    </MessagePrimitive.Root>
  );
}

export function AssistantMessage() {
  const custom = useAuiState((s) => s.message.metadata?.custom);
  const isCopied = useAuiState((s) => s.message.isCopied);
  const sources = Array.isArray(custom?.sources) ? custom.sources : [];
  const time = custom?.time;

  return (
    <MessagePrimitive.Root className="chat-message assistant-message">
      <div className="message-avatar" aria-hidden="true">
        KV
      </div>
      <div className="message-content">
        <div className="message-header-row">
          <div className="message-sender">KrishiVaani</div>
          <ActionBarPrimitive.Root className="kv-action-bar" hideWhenRunning>
            <ActionBarPrimitive.Copy
              className="kv-copy-btn"
              copiedDuration={1800}
              aria-label={isCopied ? 'Copied answer' : 'Copy answer'}
              title={isCopied ? 'Copied' : 'Copy answer'}
            >
              {isCopied ? (
                <>
                  <Check size={13} strokeWidth={2} aria-hidden="true" />
                  <span>Copied</span>
                </>
              ) : (
                <>
                  <Copy size={13} strokeWidth={1.75} aria-hidden="true" />
                  <span>Copy</span>
                </>
              )}
            </ActionBarPrimitive.Copy>
          </ActionBarPrimitive.Root>
        </div>

        <div className="message-bubble">
          <MessagePrimitive.Parts components={{ Text: AssistantMarkdownText }} />
        </div>

        <SourceList sources={sources} />

        {time && <small className="message-time kv-tabular">{time}</small>}
      </div>
    </MessagePrimitive.Root>
  );
}

function Message({ message }) {
  const isUser = message.role === 'user';

  return (
    <div className={`chat-message ${isUser ? 'user-message' : 'assistant-message'}`}>
      <div className="message-avatar" aria-hidden="true">
        {isUser ? 'You' : 'KV'}
      </div>

      <div className="message-content">
        <div className="message-sender">{isUser ? 'You' : 'KrishiVaani'}</div>

        <div className="message-bubble">{formatMessage(message.content)}</div>

        {!isUser && <SourceList sources={message.sources} />}

        {message.time && <small className="message-time kv-tabular">{message.time}</small>}
      </div>
    </div>
  );
}

export default Message;
