import apiClient from './apiClient';

export function detectLanguage(text) {
  if (/[\u0900-\u097F]/.test(text)) return 'hi';
  if (/[\u0C80-\u0CFF]/.test(text)) return 'kn';
  return 'en';
}

export async function sendChatMessage(text, language = detectLanguage(text)) {
  const response = await apiClient.post('/api/v1/chat/message', {
    content: text,
    language,
  });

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

export async function transcribeAudio(audioBlob, language = 'hi') {
  const formData = new FormData();
  formData.append('audio', audioBlob, 'voice-query.webm');
  formData.append('language', language === 'auto' ? 'hi' : language);

  const response = await apiClient.post('/api/v1/voice/transcribe', formData, {
    headers: { 'Content-Type': 'multipart/form-data' },
  });

  const text = response.data?.transcription;
  if (typeof text !== 'string' || !text.trim()) {
    throw new Error('No speech could be transcribed from the recording.');
  }
  return text.trim();
}
