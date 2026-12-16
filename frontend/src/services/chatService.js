import apiClient from './apiClient';

export function detectLanguage(text) {
  if (/[\u0900-\u097F]/.test(text)) return 'hi';
  if (/[\u0C80-\u0CFF]/.test(text)) return 'kn';
  return 'en';
}

export async function sendChatMessage(text, language = detectLanguage(text), sessionId) {
  const body = {
    content: text,
    language,
    ...(sessionId ? { sessionId } : {}),
  };
  const response = await apiClient.post('/api/v1/chat/message', body);

  const payload = response.data;
  const chatDto = payload?.data;

  const answer =
    chatDto?.answer ??
    chatDto?.content ??
    chatDto?.response ??
    payload?.message;

  if (typeof answer !== 'string' || !answer.trim()) {
    throw new Error('The API response did not contain a text answer.');
  }

  return {
    id: chatDto?.id ?? Date.now() + 1,
    answer,
    sources: Array.isArray(chatDto?.sources) ? chatDto.sources : [],
    createdAt: chatDto?.createdAt ?? null,
  };
}

export async function getChatHistory() {
  const response = await apiClient.get('/api/v1/chat/history');
  const items = response.data?.data;
  return Array.isArray(items) ? items : [];
}

export async function deleteChatMessage(id) {
  await apiClient.delete(`/api/v1/chat/history/${id}`);
}

export async function transcribeAudio(audioBlob, language = 'auto') {
  const formData = new FormData();
  formData.append('audio', audioBlob, 'voice-query.webm');
  formData.append('language', language || 'auto');

  const response = await apiClient.post('/api/v1/voice/transcribe', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });

  const text = response.data?.transcription;
  if (typeof text !== 'string' || !text.trim()) {
    throw new Error('No speech could be transcribed from the recording.');
  }
  return text.trim();
}

function prepareSpeechText(rawText, maxLen = 2900) {
  const cleaned = String(rawText || '')
    .replace(/<br\s*\/?>/gi, '. ')
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/`([^`]+)`/g, '$1')
    .replace(/\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g, '$1')
    .replace(/^\s*#{1,6}\s*/gm, '')
    .replace(/^\s*>\s*/gm, '')
    .replace(/\|/g, ', ')
    .replace(/\*\*([^*]+)\*\*/g, '$1')
    .replace(/\*([^*]+)\*/g, '$1')
    .replace(/[-*_]{3,}/g, ' ')
    .replace(/\s+/g, ' ')
    .trim();
  if (cleaned.length <= maxLen) return cleaned;
  const sliced = cleaned.slice(0, maxLen);
  const stop = Math.max(sliced.lastIndexOf('. '), sliced.lastIndexOf('। '), sliced.lastIndexOf(' '));
  return (stop > maxLen * 0.6 ? sliced.slice(0, stop + 1) : sliced).trim();
}

export async function synthesizeSpeech(text, language = detectLanguage(text)) {
  const resolvedLang = language === 'auto' || !language ? detectLanguage(text) : language;
  const speechText = prepareSpeechText(text);
  const response = await apiClient.post(
    '/api/v1/voice/tts',
    { text: speechText, language: resolvedLang },
    { responseType: 'blob' }
  );
  return response.data;
}

export async function sendVoiceQuery(audioBlob, language = 'auto', sessionId, includeAudio = true) {
  const formData = new FormData();
  formData.append('audio', audioBlob, 'voice-query.webm');
  formData.append('language', language || 'auto');
  formData.append('includeAudio', String(includeAudio));
  if (sessionId) {
    formData.append('sessionId', sessionId);
  }

  const response = await apiClient.post('/api/v1/voice/query', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });

  const data = response.data?.data;
  if (!data?.answer) {
    throw new Error('Voice pipeline did not return an answer.');
  }
  return data;
}

export async function submitEvaluationFeedback(feedback) {
  const response = await apiClient.post('/api/v1/feedback', feedback);
  return response.data?.data;
}
