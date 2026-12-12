import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import {
  AssistantRuntimeProvider,
  ComposerPrimitive,
  ThreadPrimitive,
  useAui,
  useExternalStoreRuntime,
} from '@assistant-ui/react';
import {
  ArrowDown,
  ArrowUp,
  ClipboardCheck,
  Languages,
  LogOut,
  Menu,
  MessageSquare,
  Mic,
  PanelLeft,
  PanelLeftClose,
  Plus,
  Square,
  X,
} from 'lucide-react';
import './Chat.css';
import LoadingSpinner from './LoadingSpinner';
import ErrorState from './ErrorState';
import { KrishiVaaniLogo } from './KrishiVaaniLogo';
import { AssistantMessage, UserMessage } from './Message';
import { ChatActionsContext } from './ChatActionsContext';
import FeedbackModal from './FeedbackModal';
import {
  detectLanguage,
  getChatHistory,
  sendChatMessage,
  transcribeAudio,
} from '../services/chatService';
import { removeToken } from '../services/authService';

const STARTER_PROMPTS = [
  {
    title: 'Wheat rust identification and treatment',
    prompt: 'How do I identify and treat wheat rust disease?',
  },
  {
    title: 'धान में ब्लास्ट रोग की रोकथाम',
    prompt: 'धान में ब्लास्ट रोग की रोकथाम कैसे करें?',
  },
  {
    title: 'ಹತ್ತಿ ಬೆಳೆಗೆ ಹನಿ ನೀರಾವರಿ ವೇಳಾಪಟ್ಟಿ',
    prompt: 'ಹತ್ತಿ ಬೆಳೆಗೆ ಹನಿ ನೀರಾವರಿ ವೇಳಾಪಟ್ಟಿ ಏನು?',
  },
];

function formatTimeLabel() {
  return new Date().toLocaleTimeString([], {
    hour: '2-digit',
    minute: '2-digit',
  });
}

function summarizeTitle(text) {
  const cleaned = (text || '').trim().replace(/\s+/g, ' ');
  if (!cleaned) return 'Conversation';
  return cleaned.length > 52 ? `${cleaned.slice(0, 52)}...` : cleaned;
}

function convertMessage(message) {
  return {
    id: String(message.id),
    role: message.role,
    content: [{ type: 'text', text: message.content }],
    metadata: {
      custom: {
        sources: Array.isArray(message.sources) ? message.sources : [],
        time: message.time || '',
        query: message.query || '',
        language: message.language || '',
        questionId: message.questionId || null,
      },
    },
  };
}

function VoiceDictateButton({ language, disabled, onVoiceError }) {
  const aui = useAui();
  const [recording, setRecording] = useState(false);
  const [transcribing, setTranscribing] = useState(false);
  const recorderRef = useRef(null);
  const chunksRef = useRef([]);

  const stopTracks = useCallback((stream) => {
    stream?.getTracks().forEach((track) => track.stop());
  }, []);

  async function handleToggleVoice() {
    if (recording && recorderRef.current) {
      recorderRef.current.stop();
      setRecording(false);
      return;
    }

    if (!navigator.mediaDevices?.getUserMedia || typeof MediaRecorder === 'undefined') {
      onVoiceError('Voice recording is not supported in this browser. Please type your question.');
      return;
    }

    try {
      onVoiceError('');
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const recorder = new MediaRecorder(stream);
      chunksRef.current = [];

      recorder.ondataavailable = (event) => {
        if (event.data && event.data.size > 0) {
          chunksRef.current.push(event.data);
        }
      };

      recorder.onstop = async () => {
        stopTracks(stream);
        const blob = new Blob(chunksRef.current, { type: recorder.mimeType || 'audio/webm' });
        if (blob.size === 0) return;
        setTranscribing(true);
        try {
          const text = await transcribeAudio(blob, language);
          aui.composer().setText(text);
        } catch (err) {
          onVoiceError(err.message || 'Voice transcription failed. Please try typing.');
        } finally {
          setTranscribing(false);
        }
      };

      recorderRef.current = recorder;
      recorder.start();
      setRecording(true);
    } catch {
      onVoiceError('Microphone access was denied. Enable microphone permission or type your question.');
    }
  }

  return (
    <button
      type="button"
      className={`kv-voice-btn ${recording ? 'is-recording' : ''}`}
      onClick={handleToggleVoice}
      disabled={disabled || transcribing}
      aria-label={recording ? 'Stop voice recording' : 'Record voice question'}
      aria-pressed={recording}
      title={recording ? 'Stop recording' : transcribing ? 'Transcribing audio...' : 'Ask by voice'}
    >
      {recording ? (
        <Square size={16} strokeWidth={2} aria-hidden="true" />
      ) : (
        <Mic size={18} strokeWidth={1.75} aria-hidden="true" />
      )}
    </button>
  );
}

function ChatComposer({ language, loading, onVoiceError }) {
  return (
    <ComposerPrimitive.Root className="kv-composer-form">
      <ComposerPrimitive.Input
        placeholder="Ask about crops, soil, pests, or irrigation..."
        aria-label="Your message"
        rows={1}
        maxRows={5}
        disabled={loading}
        submitMode="enter"
      />

      <div className="kv-composer-actions">
        <VoiceDictateButton
          language={language}
          disabled={loading}
          onVoiceError={onVoiceError}
        />

        <ComposerPrimitive.Send
          className="kv-send-btn"
          aria-label="Send message"
          title="Send message"
        >
          <ArrowUp size={18} strokeWidth={2} aria-hidden="true" />
        </ComposerPrimitive.Send>
      </div>
    </ComposerPrimitive.Root>
  );
}

function Chat() {
  const [error, setError] = useState('');
  const [lastFailedMessage, setLastFailedMessage] = useState('');
  const [conversations, setConversations] = useState([]);
  const [activeId, setActiveId] = useState(null);
  const [language, setLanguage] = useState('auto'); // 'auto' | 'en' | 'hi' | 'kn'
  const [loading, setLoading] = useState(false);
  const [desktopSidebarOpen, setDesktopSidebarOpen] = useState(true);
  const [mobileSidebarOpen, setMobileSidebarOpen] = useState(false);
  const [feedbackOpen, setFeedbackOpen] = useState(false);
  const [feedbackDraft, setFeedbackDraft] = useState(null);

  const activeConversation = useMemo(
    () => conversations.find((c) => c.id === activeId) || null,
    [conversations, activeId]
  );

  const messages = useMemo(
    () => activeConversation?.messages || [],
    [activeConversation]
  );

  useEffect(() => {
    let active = true;
    async function loadHistory() {
      try {
        const items = await getChatHistory();
        if (!active || items.length === 0) return;

        const hydrated = items.flatMap((q) => {
          const rows = [{ id: `q-${q.id}`, role: 'user', content: q.content }];
          if (q.answer) {
            rows.push({
              id: `a-${q.id}`,
              questionId: q.id,
              query: q.content,
              language: q.language || detectLanguage(q.answer),
              role: 'assistant',
              content: q.answer,
              sources: Array.isArray(q.sources) ? q.sources : [],
            });
          }
          return rows;
        });

        const historyId = 'saved-history';
        const firstQuestion = items[0]?.content || 'Previous conversation';
        setConversations([
          {
            id: historyId,
            title: summarizeTitle(firstQuestion),
            messages: hydrated,
          },
        ]);
        setActiveId(historyId);
      } catch {
        // Keep clean empty workspace if history fails to load
      }
    }
    loadHistory();
    return () => {
      active = false;
    };
  }, []);

  const submitQuestion = useCallback(
    async (rawText, isRetry = false) => {
      const text = rawText.trim();
      if (!text || loading) return;

      setError('');
      setLastFailedMessage('');

      let targetId = activeId;
      if (!targetId) {
        targetId = `conv-${Date.now()}`;
        setActiveId(targetId);
      }

      if (!isRetry) {
        const userMessage = {
          id: `u-${Date.now()}`,
          role: 'user',
          content: text,
          time: formatTimeLabel(),
        };

        setConversations((prev) => {
          const existing = prev.find((c) => c.id === targetId);
          if (existing) {
            return prev.map((c) =>
              c.id === targetId
                ? {
                    ...c,
                    title: c.messages.length === 0 ? summarizeTitle(text) : c.title,
                    messages: [...c.messages, userMessage],
                  }
                : c
            );
          }
          return [
            {
              id: targetId,
              title: summarizeTitle(text),
              messages: [userMessage],
            },
            ...prev,
          ];
        });
      }

      setLoading(true);
      try {
        const resolvedLang = language === 'auto' ? detectLanguage(text) : language;
        const { id, answer, sources } = await sendChatMessage(text, resolvedLang, targetId);
        const assistantMessage = {
          id: id || `a-${Date.now() + 1}`,
          questionId: typeof id === 'number' ? id : null,
          query: text,
          language: resolvedLang,
          role: 'assistant',
          content: answer,
          sources,
          time: formatTimeLabel(),
        };

        setConversations((prev) =>
          prev.map((c) =>
            c.id === targetId
              ? { ...c, messages: [...c.messages, assistantMessage] }
              : c
          )
        );
      } catch (err) {
        setError(err.message || 'Please check your connection and try again.');
        setLastFailedMessage(text);
      } finally {
        setLoading(false);
      }
    },
    [activeId, language, loading]
  );

  const runtime = useExternalStoreRuntime({
    messages,
    isRunning: loading,
    convertMessage,
    onNew: async (appendMessage) => {
      const textPart = appendMessage.content.find((part) => part.type === 'text');
      const text = textPart?.text || '';
      await submitQuestion(text, false);
    },
  });

  const messageComponents = useMemo(
    () => ({
      UserMessage,
      AssistantMessage,
    }),
    []
  );

  function handleNewConversation() {
    setActiveId(null);
    setError('');
    setLastFailedMessage('');
    setMobileSidebarOpen(false);
  }

  function handleSelectConversation(convId) {
    setActiveId(convId);
    setError('');
    setLastFailedMessage('');
    setMobileSidebarOpen(false);
  }

  function handleOpenEvaluate(payload) {
    if (payload) {
      setFeedbackDraft(payload);
    } else {
      const lastAssistant = [...messages].reverse().find((m) => m.role === 'assistant');
      const lastUser = [...messages].reverse().find((m) => m.role === 'user');
      setFeedbackDraft({
        questionId: lastAssistant?.questionId || null,
        query: lastAssistant?.query || lastUser?.content || '',
        answer: lastAssistant?.content || '',
        language: lastAssistant?.language || (language === 'auto' ? 'en' : language),
      });
    }
    setFeedbackOpen(true);
  }

  const chatActions = useMemo(
    () => ({
      onEvaluate: handleOpenEvaluate,
    }),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [messages, language]
  );

  const isEmpty = messages.length === 0;

  return (
    <div className="chat-page">
      {mobileSidebarOpen && (
        <div
          className="sidebar-backdrop"
          onClick={() => setMobileSidebarOpen(false)}
          aria-hidden="true"
        />
      )}

      <aside
        className={`chat-sidebar ${desktopSidebarOpen ? '' : 'is-collapsed'} ${
          mobileSidebarOpen ? 'open' : ''
        }`}
        aria-label="Workspace navigation"
      >
        <div className="brand">
          <div className="brand-identity">
            <KrishiVaaniLogo height={32} className="brand-logo" />
          </div>

          <button
            type="button"
            className="sidebar-collapse-btn"
            aria-label="Collapse sidebar"
            title="Collapse sidebar"
            onClick={() => setDesktopSidebarOpen(false)}
          >
            <PanelLeftClose size={16} strokeWidth={1.75} />
          </button>

          <button
            type="button"
            className="sidebar-close-btn"
            aria-label="Close navigation menu"
            onClick={() => setMobileSidebarOpen(false)}
          >
            <X size={18} strokeWidth={1.75} />
          </button>
        </div>

        <button
          type="button"
          className="new-chat-button"
          onClick={handleNewConversation}
        >
          <Plus size={16} strokeWidth={2} aria-hidden="true" />
          <span>New conversation</span>
        </button>

        <nav className="sidebar-history" aria-label="Recent conversations">
          <div className="sidebar-section-label">Recent</div>
          {conversations.length === 0 ? (
            <p className="sidebar-empty-note">No past conversations yet</p>
          ) : (
            <ul className="sidebar-conv-list">
              {conversations.map((conv) => (
                <li key={conv.id}>
                  <button
                    type="button"
                    className={`sidebar-conv-item ${conv.id === activeId ? 'is-active' : ''}`}
                    onClick={() => handleSelectConversation(conv.id)}
                    title={conv.title}
                  >
                    <MessageSquare size={14} strokeWidth={1.75} aria-hidden="true" />
                    <span>{conv.title}</span>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </nav>
      </aside>

      <main className="chat-main">
        <header className="chat-header">
          <div className="chat-header-left">
            <button
              type="button"
              className="mobile-menu-button"
              aria-label="Toggle navigation menu"
              aria-expanded={mobileSidebarOpen}
              onClick={() => setMobileSidebarOpen((prev) => !prev)}
            >
              <Menu size={18} strokeWidth={1.75} aria-hidden="true" />
            </button>

            {!desktopSidebarOpen && (
              <button
                type="button"
                className="desktop-expand-btn"
                aria-label="Expand sidebar"
                title="Expand sidebar"
                onClick={() => setDesktopSidebarOpen(true)}
              >
                <PanelLeft size={16} strokeWidth={1.75} aria-hidden="true" />
              </button>
            )}

            {activeConversation && (
              <h1 className="chat-active-title" title={activeConversation.title}>
                {activeConversation.title}
              </h1>
            )}
          </div>

          <div className="chat-header-controls">
            <label htmlFor="kv-language-select" className="kv-lang-control">
              <Languages size={15} strokeWidth={1.75} aria-hidden="true" />
              <select
                id="kv-language-select"
                className="kv-lang-select"
                aria-label="Response language"
                value={language}
                onChange={(e) => setLanguage(e.target.value)}
              >
                <option value="auto">Auto Detect</option>
                <option value="en">English (EN)</option>
                <option value="hi">हिन्दी (HI)</option>
                <option value="kn">ಕನ್ನಡ (KN)</option>
              </select>
            </label>

            <button
              type="button"
              className="logout-button"
              onClick={() => handleOpenEvaluate()}
              aria-label="Open evaluation feedback form"
              title="Evaluate AI response"
            >
              <ClipboardCheck size={15} strokeWidth={1.75} aria-hidden="true" />
              <span>Evaluate</span>
            </button>

            <button
              type="button"
              className="logout-button"
              onClick={() => {
                removeToken();
                window.location.href = '/login';
              }}
            >
              <LogOut size={15} strokeWidth={1.75} aria-hidden="true" />
              <span>Logout</span>
            </button>
          </div>
        </header>

        <ChatActionsContext.Provider value={chatActions}>
          <AssistantRuntimeProvider runtime={runtime}>
          <ThreadPrimitive.Root className="kv-thread">
            {isEmpty ? (
              <div className="kv-empty-viewport">
                <div className="kv-empty-workspace">
                  <div className="kv-empty-header">
                    <h2>What are you growing today?</h2>
                    <p>
                      Crop, soil, pest, and irrigation advice from ICAR advisories in English,
                      हिन्दी, and ಕನ್ನಡ.
                    </p>
                  </div>

                  <ChatComposer
                    language={language}
                    loading={loading}
                    onVoiceError={(msg) => setError(msg)}
                  />

                  {error && (
                    <ErrorState
                      message={error}
                      onRetry={
                        lastFailedMessage
                          ? () => submitQuestion(lastFailedMessage, true)
                          : undefined
                      }
                    />
                  )}

                  <div className="kv-suggestions" role="group" aria-label="Sample farming questions">
                    {STARTER_PROMPTS.map((item) => (
                      <button
                        key={item.title}
                        type="button"
                        className="kv-suggestion-row"
                        onClick={() => submitQuestion(item.prompt, false)}
                      >
                        <span className="kv-suggestion-title">{item.title}</span>
                        <span className="kv-suggestion-prompt">{item.prompt}</span>
                      </button>
                    ))}
                  </div>
                </div>
              </div>
            ) : (
              <>
                <ThreadPrimitive.Viewport className="chat-messages">
                  <div className="kv-thread-inner">
                    <ThreadPrimitive.Messages components={messageComponents} />

                    {loading && <LoadingSpinner />}

                    {error && (
                      <ErrorState
                        message={error}
                        onRetry={
                          lastFailedMessage
                            ? () => submitQuestion(lastFailedMessage, true)
                            : undefined
                        }
                      />
                    )}
                  </div>
                </ThreadPrimitive.Viewport>

                <ThreadPrimitive.ScrollToBottom
                  className="kv-scroll-bottom"
                  aria-label="Scroll to latest message"
                >
                  <ArrowDown size={16} strokeWidth={2} aria-hidden="true" />
                </ThreadPrimitive.ScrollToBottom>

                <div className="chat-composer">
                  <ChatComposer
                    language={language}
                    loading={loading}
                    onVoiceError={(msg) => setError(msg)}
                  />
                </div>
              </>
            )}
          </ThreadPrimitive.Root>
          </AssistantRuntimeProvider>
        </ChatActionsContext.Provider>
      </main>

      {feedbackOpen && (
        <FeedbackModal
          key={`${feedbackDraft?.questionId || 'new'}-${feedbackDraft?.answer?.slice(0, 16) || 'empty'}`}
          isOpen
          initialData={feedbackDraft}
          onClose={() => setFeedbackOpen(false)}
        />
      )}
    </div>
  );
}

export default Chat;
