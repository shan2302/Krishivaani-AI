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
  Bug,
  ClipboardCheck,
  Landmark,
  Languages,
  LogOut,
  Menu,
  MessageSquare,
  Mic,
  MoreVertical,
  PanelLeft,
  PanelLeftClose,
  Plus,
  ShieldCheck,
  Sprout,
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
import { getUser, removeToken } from '../services/authService';
import { useI18n } from '../i18n/LanguageContext';
import { LANGUAGES, getQuickTopics, getStarterPrompts } from '../i18n/translations';

function formatTimeLabel(locale) {
  return new Date().toLocaleTimeString(locale, {
    hour: '2-digit',
    minute: '2-digit',
  });
}

function summarizeTitle(text, fallbackTitle = 'Conversation') {
  const cleaned = (text || '').trim().replace(/\s+/g, ' ');
  if (!cleaned) return fallbackTitle;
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
        createdAt: message.createdAt || null,
        query: message.query || '',
        language: message.language || '',
        questionId: message.questionId || null,
      },
    },
  };
}

function VoiceDictateButton({ language, disabled, onVoiceError }) {
  const { t } = useI18n();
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
      onVoiceError(t('chat.voiceUnsupported'));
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
          onVoiceError(err.message || t('chat.transcriptionFailed'));
        } finally {
          setTranscribing(false);
        }
      };

      recorderRef.current = recorder;
      recorder.start();
      setRecording(true);
    } catch {
      onVoiceError(t('chat.micDenied'));
    }
  }

  return (
    <button
      type="button"
      className={`kv-voice-btn ${recording ? 'is-recording' : ''}`}
      onClick={handleToggleVoice}
      disabled={disabled || transcribing}
      aria-label={recording ? t('chat.stopRecording') : t('chat.recordVoiceQuestion')}
      aria-pressed={recording}
      title={
        recording
          ? t('chat.stopRecording')
          : transcribing
            ? t('chat.transcribing')
            : t('chat.askByVoice')
      }
    >
      {recording ? (
        <>
          <Square size={16} strokeWidth={2.2} aria-hidden="true" />
          <span>{t('chat.listening')}</span>
        </>
      ) : (
        <>
          <Mic size={19} strokeWidth={2} aria-hidden="true" />
          <span>{transcribing ? t('chat.transcribing') : t('chat.speak')}</span>
        </>
      )}
    </button>
  );
}

const QUICK_TOPIC_ICONS = {
  fertiliser: Sprout,
  pest: Bug,
  schemes: ShieldCheck,
  loan: Landmark,
};

function QuickTopicsBar({ topics, disabled, onPick }) {
  const { t } = useI18n();
  if (!Array.isArray(topics) || topics.length === 0) return null;

  return (
    <div className="kv-quick-topics" role="group" aria-label={t('chat.quickTopicsLabel')}>
      {topics.map((topic) => {
        const Icon = QUICK_TOPIC_ICONS[topic.id] || Sprout;
        return (
          <button
            key={topic.id}
            type="button"
            className="kv-quick-chip"
            disabled={disabled}
            onClick={() => onPick(topic.prompt)}
          >
            <Icon size={15} strokeWidth={2} aria-hidden="true" />
            <span>{topic.label}</span>
          </button>
        );
      })}
    </div>
  );
}

function ChatComposer({ language, loading, onVoiceError, quickTopics, onQuickPick }) {
  const { t } = useI18n();
  return (
    <div className="kv-composer-wrap">
      {quickTopics && onQuickPick && (
        <QuickTopicsBar topics={quickTopics} disabled={loading} onPick={onQuickPick} />
      )}
      <ComposerPrimitive.Root className="kv-composer-form">
        <ComposerPrimitive.Input
          placeholder={t('chat.composerPlaceholder')}
          aria-label={t('chat.yourMessage')}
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
            aria-label={t('chat.sendMessage')}
            title={t('chat.sendMessage')}
          >
            <ArrowUp size={19} strokeWidth={2.2} aria-hidden="true" />
          </ComposerPrimitive.Send>
        </div>
      </ComposerPrimitive.Root>
    </div>
  );
}

function Chat() {
  const { language: uiLanguage, setLanguage: setUiLanguage, locale, t } = useI18n();
  const [error, setError] = useState('');
  const [lastFailedMessage, setLastFailedMessage] = useState('');
  const [conversations, setConversations] = useState([]);
  const [activeId, setActiveId] = useState(null);
  const [language, setLanguage] = useState(uiLanguage); // 'en' | 'hi' | 'kn'
  const [loading, setLoading] = useState(false);
  const [desktopSidebarOpen, setDesktopSidebarOpen] = useState(true);
  const [mobileSidebarOpen, setMobileSidebarOpen] = useState(false);
  const [accountMenuOpen, setAccountMenuOpen] = useState(false);
  const [feedbackOpen, setFeedbackOpen] = useState(false);
  const [feedbackDraft, setFeedbackDraft] = useState(null);
  const accountMenuRef = useRef(null);

  const userProfile = useMemo(() => getUser(), []);
  const isAdminUser = userProfile?.role === 'ADMIN';
  const starterPrompts = useMemo(() => getStarterPrompts(language), [language]);
  const quickTopics = useMemo(() => getQuickTopics(language), [language]);

  useEffect(() => {
    function handleOutsideClick(e) {
      if (accountMenuRef.current && !accountMenuRef.current.contains(e.target)) {
        setAccountMenuOpen(false);
      }
    }
    document.addEventListener('mousedown', handleOutsideClick);
    return () => document.removeEventListener('mousedown', handleOutsideClick);
  }, []);

  useEffect(() => {
    setLanguage(uiLanguage);
  }, [uiLanguage]);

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
              createdAt: q.createdAt || null,
            });
          }
          return rows;
        });

        const historyId = 'saved-history';
        const firstQuestion = items[0]?.content || t('chat.previousConversation');
        setConversations([
          {
            id: historyId,
            title: summarizeTitle(firstQuestion, t('chat.defaultConversationTitle')),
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
          time: formatTimeLabel(locale),
        };

        setConversations((prev) => {
          const existing = prev.find((c) => c.id === targetId);
          if (existing) {
            return prev.map((c) =>
              c.id === targetId
                ? {
                    ...c,
                    title:
                      c.messages.length === 0
                        ? summarizeTitle(text, t('chat.defaultConversationTitle'))
                        : c.title,
                    messages: [...c.messages, userMessage],
                  }
                : c
            );
          }
          return [
            {
              id: targetId,
              title: summarizeTitle(text, t('chat.defaultConversationTitle')),
              messages: [userMessage],
            },
            ...prev,
          ];
        });
      }

      setLoading(true);
      try {
        const resolvedLang = language;
        const { id, answer, sources, createdAt } = await sendChatMessage(text, resolvedLang, targetId);
        const assistantMessage = {
          id: id || `a-${Date.now() + 1}`,
          questionId: typeof id === 'number' ? id : null,
          query: text,
          language: detectLanguage(answer) || resolvedLang,
          role: 'assistant',
          content: answer,
          sources,
          createdAt: createdAt || new Date().toISOString(),
          time: formatTimeLabel(locale),
        };

        setConversations((prev) =>
          prev.map((c) =>
            c.id === targetId
              ? { ...c, messages: [...c.messages, assistantMessage] }
              : c
          )
        );
      } catch (err) {
        setError(err.message || t('chat.connectionError'));
        setLastFailedMessage(text);
      } finally {
        setLoading(false);
      }
    },
    [activeId, language, loading, locale, t]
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
        language: lastAssistant?.language || language,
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
        aria-label={t('chat.workspaceNavigation')}
      >
        <div className="brand">
          <div className="brand-identity">
            <KrishiVaaniLogo height={32} className="brand-logo" />
          </div>

          <button
            type="button"
            className="sidebar-collapse-btn"
            aria-label={t('chat.collapseSidebar')}
            title={t('chat.collapseSidebar')}
            onClick={() => setDesktopSidebarOpen(false)}
          >
            <PanelLeftClose size={16} strokeWidth={1.75} />
          </button>

          <button
            type="button"
            className="sidebar-close-btn"
            aria-label={t('chat.closeNavigation')}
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
          <span>{t('chat.newConversation')}</span>
        </button>

        <nav className="sidebar-history" aria-label={t('chat.recentConversations')}>
          <div className="sidebar-section-label">{t('chat.recent')}</div>
          {conversations.length === 0 ? (
            <p className="sidebar-empty-note">{t('chat.noPastConversations')}</p>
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
              aria-label={t('chat.toggleNavigation')}
              aria-expanded={mobileSidebarOpen}
              onClick={() => setMobileSidebarOpen((prev) => !prev)}
            >
              <Menu size={18} strokeWidth={1.75} aria-hidden="true" />
            </button>

            {!desktopSidebarOpen && (
              <button
                type="button"
                className="desktop-expand-btn"
                aria-label={t('chat.expandSidebar')}
                title={t('chat.expandSidebar')}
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
                aria-label={t('chat.responseLanguage')}
                value={language}
                onChange={(e) => {
                  setLanguage(e.target.value);
                  setUiLanguage(e.target.value);
                }}
              >
                {LANGUAGES.map((item) => (
                  <option key={item.code} value={item.code} lang={item.code}>
                    {item.nativeLabel}
                  </option>
                ))}
              </select>
            </label>

            {isAdminUser && (
              <button
                type="button"
                className="logout-button"
                onClick={() => handleOpenEvaluate()}
                aria-label={t('chat.evaluateAiResponse')}
                title={t('chat.evaluateAiResponse')}
              >
                <ClipboardCheck size={15} strokeWidth={1.75} aria-hidden="true" />
                <span>{t('chat.evaluate')}</span>
              </button>
            )}

            <div className="kv-account-menu-wrap" ref={accountMenuRef}>
              <button
                type="button"
                className="logout-button kv-menu-trigger"
                aria-label={t('chat.accountMenu')}
                aria-expanded={accountMenuOpen}
                aria-haspopup="menu"
                onClick={() => setAccountMenuOpen((prev) => !prev)}
              >
                <MoreVertical size={18} strokeWidth={2} aria-hidden="true" />
              </button>

              {accountMenuOpen && (
                <div className="kv-account-dropdown" role="menu" aria-label={t('chat.accountMenu')}>
                  <div className="kv-account-info">
                    <strong>{userProfile?.name || t('chat.farmerAccount')}</strong>
                    {userProfile?.email && <span>{userProfile.email}</span>}
                  </div>
                  <button
                    type="button"
                    role="menuitem"
                    className="kv-account-logout"
                    onClick={() => {
                      removeToken();
                      window.location.href = '/login';
                    }}
                  >
                    <LogOut size={15} strokeWidth={1.75} aria-hidden="true" />
                    <span>{t('chat.logout')}</span>
                  </button>
                </div>
              )}
            </div>
          </div>
        </header>

        <ChatActionsContext.Provider value={chatActions}>
          <AssistantRuntimeProvider runtime={runtime}>
          <ThreadPrimitive.Root className="kv-thread">
            {isEmpty ? (
              <div className="kv-empty-viewport">
                <div className="kv-empty-workspace">
                  <div className="kv-empty-header">
                    <h2>{t('chat.emptyTitle')}</h2>
                    <p>{t('chat.emptySubtitle')}</p>
                  </div>

                  <ChatComposer
                    language={language}
                    loading={loading}
                    onVoiceError={(msg) => setError(msg)}
                    quickTopics={quickTopics}
                    onQuickPick={(prompt) => submitQuestion(prompt, false)}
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

                  <div
                    className="kv-suggestions"
                    role="group"
                    aria-label={t('chat.sampleQuestions')}
                  >
                    {starterPrompts.map((item) => (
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
                  aria-label={t('chat.scrollLatest')}
                >
                  <ArrowDown size={16} strokeWidth={2} aria-hidden="true" />
                </ThreadPrimitive.ScrollToBottom>

                <div className="chat-composer">
                  <ChatComposer
                    language={language}
                    loading={loading}
                    onVoiceError={(msg) => setError(msg)}
                    quickTopics={quickTopics}
                    onQuickPick={(prompt) => submitQuestion(prompt, false)}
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
