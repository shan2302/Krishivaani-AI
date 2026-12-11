# KV-063: Connect Chat Component to Backend API (Axios) — Implementation Guide

| Metadata | Details |
| :--- | :--- |
| **Jira Issue** | **KV-063** |
| **Task Name** | Connect Chat component to backend API (Axios) |
| **Epic** | React Frontend · Week 3 |
| **Story Points** | 3 |
| **Priority** | Medium |
| **Assignee** | Shantanu |
| **Labels** | `react`, `frontend`, `api` |

---

## 1. Current Status Check (Why KV-063 Is Not Done Yet)

Based on inspecting the codebase:
- `axios` is **not installed** in `frontend/package.json` (currently only `bootstrap`, `react`, `react-dom`, and `react-router-dom` are listed).
- No file under `frontend/src/` imports or configures `axios`.
- `frontend/src/components/Chat.jsx` currently connects to the backend using an inline `fetch(apiUrl, ...)` call instead of an Axios client/service layer, and does not fetch chat history (`GET /api/v1/chat/history`) or share an Axios interceptor for JWT tokens and backend error parsing.

---

## 2. Goal & Architecture

Replace the inline `fetch()` call in `Chat.jsx` with a clean, reusable **Axios API client** (`apiClient.js`) and **chat service module** (`chatService.js`) that:
1. Centralizes the backend base URL, request timeout, and `Authorization: Bearer <token>` header injection via an Axios request interceptor.
2. Normalizes backend `ErrorResponseDTO` / `ApiResponse` errors and handles `401 Unauthorized` responses consistently via an Axios response interceptor.
3. Connects `Chat.jsx` to `POST /api/v1/chat/message` (preserving `answer`, `sources` citations, retry, and `detectLanguage`) and optionally loads/clears history via `GET /api/v1/chat/history`.

```text
Chat.jsx ──▶ chatService.js ──▶ apiClient.js (Axios + Interceptors)
                                      │
                                      ├─ POST /api/v1/chat/message
                                      ├─ GET  /api/v1/chat/history
                                      └─ DELETE /api/v1/chat/history/{id}
                                      ▼
                        Spring Boot ChatController (port 8080)
                        Returns ApiResponse<ChatResponseDTO>
```

---

## 3. Prerequisites & Dependencies

- Backend `ChatController` running on `http://localhost:8080` (`POST /api/v1/chat/message`, `GET /api/v1/chat/history`, `DELETE /api/v1/chat/history/{id}`).
- `SecurityConfig.java` CORS already permits `http://localhost:5173` and `http://localhost:5174` with `Authorization`, `Content-Type`, and `Accept` headers.
- Existing `frontend/src/services/authService.js` (`getToken`, `removeToken` using `localStorage` key `kv_token`).
- Install `axios` in `frontend/`.

---

## 4. Files to Create or Modify

- **Modify:** `frontend/package.json` (via `npm install axios`)
- **Modify:** `frontend/.env` and `frontend/.env.example` (add `VITE_API_BASE_URL=http://localhost:8080`)
- **Create:** `frontend/src/services/apiClient.js`
- **Create:** `frontend/src/services/chatService.js`
- **Modify:** `frontend/src/components/Chat.jsx`

---

## 5. Step-by-Step Instructions

1. **Install Axios** inside `frontend/`:
   ```bash
   cd frontend
   npm install axios
   ```
   *(On Windows PowerShell if `npm.ps1` is blocked by execution policy, run `npm.cmd install axios`.)*
2. **Update environment variables** in `frontend/.env` and `frontend/.env.example` to include `VITE_API_BASE_URL=http://localhost:8080`.
3. **Create `frontend/src/services/apiClient.js`** with `axios.create(...)`, a request interceptor that reads `getToken()` from `authService.js`, and a response interceptor that extracts clean error messages from Spring Boot's `ErrorResponseDTO` (`err.response?.data?.message`).
4. **Create `frontend/src/services/chatService.js`** exporting `sendChatMessage(content, language)`, `getChatHistory()`, `deleteChatMessage(id)`, and `detectLanguage(text)`.
5. **Update `frontend/src/components/Chat.jsx`** to:
   - Replace the inline `fetch()` block in `sendMessage` with `await sendChatMessage(text)`.
   - Optionally load persisted history from `GET /api/v1/chat/history` on mount (keeping the welcome message fallback if history is empty or if the request fails gracefully).

---

## 6. Reference Code

### 6.1 `frontend/.env` & `frontend/.env.example`
```properties
# KrishiVaani Frontend Environment Variables
VITE_API_BASE_URL=http://localhost:8080
VITE_CHAT_API_URL=http://localhost:8080/api/v1/chat/message
```

### 6.2 `frontend/src/services/apiClient.js`
```javascript
import axios from 'axios';
import { getToken, removeToken } from './authService';

const baseURL =
  import.meta.env.VITE_API_BASE_URL?.replace(/\/+$/, '') || 'http://localhost:8080';

const apiClient = axios.create({
  baseURL,
  timeout: 30000, // 30s timeout for LLM + PgVector RAG responses
  headers: {
    'Content-Type': 'application/json',
    Accept: 'application/json',
  },
});

// Attach JWT Bearer token if present
apiClient.interceptors.request.use(
  (config) => {
    const token = getToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

// Normalize Spring Boot ErrorResponseDTO / network errors into standard Error messages
apiClient.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status;
    const serverData = error.response?.data;

    if (status === 401) {
      removeToken();
      if (window.location.pathname !== '/login') {
        window.location.href = '/login';
      }
    }

    const detailMessage =
      Array.isArray(serverData?.details) && serverData.details.length > 0
        ? serverData.details[0]
        : null;

    const friendlyMessage =
      detailMessage ||
      serverData?.message ||
      (error.code === 'ECONNABORTED'
        ? 'The server took too long to respond. Please try again.'
        : null) ||
      (status ? `Request failed with HTTP ${status}` : 'Unable to reach KrishiVaani server.');

    return Promise.reject(new Error(friendlyMessage));
  }
);

export default apiClient;
```

### 6.3 `frontend/src/services/chatService.js`
```javascript
import apiClient from './apiClient';

export function detectLanguage(text) {
  if (/[\u0900-\u097F]/.test(text)) return 'hi';
  if (/[\u0C80-\u0CFF]/.test(text)) return 'kn';
  return 'en';
}

/**
 * Sends a farmer question to POST /api/v1/chat/message.
 * Backend returns ApiResponse<ChatResponseDTO>:
 * { success: true, data: { id, content, language, answer, sources, createdAt, updatedAt }, message }
 */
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

/**
 * Fetches saved chat history from GET /api/v1/chat/history.
 */
export async function getChatHistory() {
  const response = await apiClient.get('/api/v1/chat/history');
  const items = response.data?.data;
  return Array.isArray(items) ? items : [];
}

/**
 * Deletes a single chat entry via DELETE /api/v1/chat/history/{id}.
 */
export async function deleteChatMessage(id) {
  await apiClient.delete(`/api/v1/chat/history/${id}`);
}
```

### 6.4 `frontend/src/components/Chat.jsx` (Updated `sendMessage` & Optional History Load)
Replace the `fetch(...)` block inside `Chat.jsx` with `chatService.js`:

```jsx
import { useEffect, useRef, useState } from 'react';
import Message from './Message';
import './Chat.css';
import LoadingSpinner from './LoadingSpinner';
import ErrorState from './ErrorState';
import { sendChatMessage } from '../services/chatService';
import { removeToken } from '../services/authService';

const WELCOME_MESSAGE = {
  id: 1,
  role: 'assistant',
  content:
    'Namaste! I am KrishiVaani AI. Ask me anything about farming, crops, soil health, or irrigation.',
  time: 'Welcome',
};

function Chat() {
  const [error, setError] = useState('');
  const [lastFailedMessage, setLastFailedMessage] = useState('');
  const [messages, setMessages] = useState([WELCOME_MESSAGE]);
  const [input, setInput] = useState('');
  const [loading, setLoading] = useState(false);
  const bottomRef = useRef(null);

  useEffect(() => {
    bottomRef.current?.scrollIntoView({ behavior: 'smooth' });
  }, [messages, loading]);

  async function sendMessage(event, retryText) {
    event?.preventDefault();

    const isRetry = typeof retryText === 'string';
    const text = (isRetry ? retryText : input).trim();

    if (!text || loading) return;

    setError('');
    setLastFailedMessage('');

    const userMessage = {
      id: Date.now(),
      role: 'user',
      content: text,
      time: new Date().toLocaleTimeString([], {
        hour: '2-digit',
        minute: '2-digit',
      }),
    };

    if (!isRetry) {
      setMessages((previous) => [...previous, userMessage]);
      setInput('');
    }
    setLoading(true);

    try {
      const { id, answer, sources } = await sendChatMessage(text);

      setMessages((previous) => [
        ...previous,
        {
          id: id || Date.now() + 1,
          role: 'assistant',
          content: answer,
          sources,
          time: new Date().toLocaleTimeString([], {
            hour: '2-digit',
            minute: '2-digit',
          }),
        },
      ]);
    } catch (err) {
      setError(err.message || 'Please check your connection and try again.');
      setLastFailedMessage(text);
    } finally {
      setLoading(false);
    }
  }

  // ...keep the existing JSX return block; in the Logout button you can call removeToken()...
```

> **Optional History Sync (`useEffect`):** If you want previous Q&As from `GET /api/v1/chat/history` to populate when opening `/`, add a `useEffect` calling `getChatHistory()` and mapping each `{ id, content, answer, createdAt }` record into a user + assistant message pair. Note that `GET /api/v1/chat/history` currently returns all questions globally (not filtered per user), so only enable it if shared history is desired.

---

## 7. How to Verify

1. **Install, Lint, and Build Frontend:**
   ```bash
   cd frontend
   npm.cmd install axios
   npm.cmd run lint
   npm.cmd run build
   ```
2. **Run Backend & Frontend Together:**
   - Start Spring Boot backend on port `8080`.
   - Start Vite dev server (`npm.cmd run dev`) and open `http://localhost:5173`.
3. **Verify in Browser DevTools (Network Tab):**
   - Log in at `/login` so `kv_token` is stored in `localStorage`.
   - Send `"How do I control wheat rust?"` in the chat input.
   - Confirm an XHR/Fetch request goes to `POST http://localhost:8080/api/v1/chat/message` with `Authorization: Bearer <token>` and `Content-Type: application/json`.
   - Confirm `201 Created` returns `{ success: true, data: { answer: "...", sources: [...] } }` and renders in the chat bubble + `SourceList`.
   - Send a too-short message (e.g. `"Hi"` — `ChatRequestDTO` requires `min = 3`): confirm Axios interceptor surfaces the `400 Bad Request` validation message in `ErrorState` and clicking **Try again** retries cleanly.
   - Stop the backend and send a message: confirm `ErrorState` displays `"Unable to reach KrishiVaani server."` without crashing.

---

## 8. Definition of Done Checklist

- [ ] `axios` installed and listed in `frontend/package.json`.
- [ ] `frontend/src/services/apiClient.js` created with base URL, timeout, auth request interceptor, and error response interceptor.
- [ ] `frontend/src/services/chatService.js` created (`sendChatMessage`, `getChatHistory`, `deleteChatMessage`, `detectLanguage`).
- [ ] `frontend/src/components/Chat.jsx` refactored from `fetch()` to `sendChatMessage(...)` with `sources` and error retry working.
- [ ] `npm.cmd run lint` and `npm.cmd run build` pass with zero errors.
- [ ] End-to-end chat request + error state verified in browser against running Spring Boot backend.
- [ ] Changes committed and pushed, then **KV-063** marked **DONE**.

---

## 9. Common Mistakes & Gotchas

- **Axios double `.data` nesting:** Axios wraps the HTTP JSON body in `response.data`, and Spring Boot's `ApiResponse<ChatResponseDTO>` puts the DTO inside `data`. Therefore the chat payload lives at `response.data.data` (`response.data.data.answer` and `response.data.data.sources`).
- **Vite env prefix:** Only variables prefixed with `VITE_` (e.g. `VITE_API_BASE_URL`) are exposed to React via `import.meta.env`; restart `npm run dev` after editing `.env`.
- **LLM timeout too short:** Groq + PgVector RAG calls can take 5–15 seconds on cold starts; keep `timeout: 30000` (30s) in `apiClient.js` instead of a short 5s timeout.
- **Trailing slash in `VITE_API_BASE_URL`:** Stripping trailing slashes (`replace(/\/+$/, '')`) avoids double-slash URLs like `http://localhost:8080//api/v1/chat/message`.
