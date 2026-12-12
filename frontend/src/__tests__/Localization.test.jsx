import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { LanguageProvider, useI18n } from '../i18n/LanguageContext';
import LanguageGate from '../components/LanguageGate';
import LoginPage from '../pages/LoginPage';
import Chat from '../components/Chat';
import * as chatService from '../services/chatService';

vi.mock('../services/chatService', async () => {
  const actual = await vi.importActual('../services/chatService');
  return {
    ...actual,
    getChatHistory: vi.fn(),
    sendChatMessage: vi.fn(),
    synthesizeSpeech: vi.fn(),
    submitEvaluationFeedback: vi.fn(),
  };
});

function AuthHarness() {
  const { hasChosenLanguage } = useI18n();
  if (!hasChosenLanguage) return <LanguageGate />;
  return (
    <MemoryRouter>
      <LoginPage />
    </MemoryRouter>
  );
}

describe('Language selection and localization', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    localStorage.clear();
    chatService.getChatHistory.mockResolvedValue([]);
  });

  it('asks for a language first and switches the whole login screen to Hindi', async () => {
    render(
      <LanguageProvider>
        <AuthHarness />
      </LanguageProvider>
    );

    expect(screen.getByRole('heading', { name: 'Choose your language' })).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Welcome Back' })).not.toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /Hindi — हिन्दी/i }));

    expect(await screen.findByRole('heading', { name: 'वापसी पर स्वागत है' })).toBeInTheDocument();
    expect(localStorage.getItem('kv-ui-language')).toBe('hi');

    fireEvent.click(screen.getByRole('button', { name: 'साइन इन करें' }));
    expect(await screen.findByText('ईमेल आवश्यक है')).toBeInTheDocument();
    expect(screen.getByText('पासवर्ड आवश्यक है')).toBeInTheDocument();
  });

  it('renders the chat workspace in Kannada when Kannada is stored', async () => {
    localStorage.setItem('kv-ui-language', 'kn');

    render(
      <LanguageProvider>
        <Chat />
      </LanguageProvider>
    );

    expect(await screen.findByText('ಇಂದು ನೀವು ಏನು ಬೆಳೆಯುತ್ತಿದ್ದೀರಿ?')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'ಹೊಸ ಸಂಭಾಷಣೆ' })).toBeInTheDocument();
    expect(screen.getByLabelText('ನಿಮ್ಮ ಸಂದೇಶ')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'ಸಂದೇಶ ಕಳುಹಿಸಿ' })).toBeInTheDocument();
    expect(screen.getByText('ಇನ್ನೂ ಹಿಂದಿನ ಸಂಭಾಷಣೆಗಳಿಲ್ಲ')).toBeInTheDocument();

    chatService.sendChatMessage.mockResolvedValue({
      id: 71,
      answer: 'ಸಾರಜನಕದ ಕೊರತೆಗೆ ಯೂರಿಯಾ ಎರಡು ಹಂತದಲ್ಲಿ ಹಾಕಿ.',
      sources: [],
    });

    fireEvent.change(screen.getByLabelText('ನಿಮ್ಮ ಸಂದೇಶ'), {
      target: { value: 'ಭತ್ತದ ಎಲೆ ಹಳದಿಯಾಗಿದೆ ಏನು ಮಾಡಬೇಕು?' },
    });
    fireEvent.click(screen.getByRole('button', { name: 'ಸಂದೇಶ ಕಳುಹಿಸಿ' }));

    await waitFor(() => {
      expect(chatService.sendChatMessage).toHaveBeenCalledWith(
        'ಭತ್ತದ ಎಲೆ ಹಳದಿಯಾಗಿದೆ ಏನು ಮಾಡಬೇಕು?',
        'kn',
        expect.any(String)
      );
    });
    expect(
      await screen.findByText('ಸಾರಜನಕದ ಕೊರತೆಗೆ ಯೂರಿಯಾ ಎರಡು ಹಂತದಲ್ಲಿ ಹಾಕಿ.')
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'ಉತ್ತರ ಕೇಳಿ' })).toBeInTheDocument();
  });

  it('keeps English as the default for returning users and remembers a change', async () => {
    localStorage.setItem('kv-ui-language', 'en');

    render(
      <LanguageProvider>
        <Chat />
      </LanguageProvider>
    );

    expect(await screen.findByText('What are you growing today?')).toBeInTheDocument();

    fireEvent.change(screen.getByLabelText('Response language'), { target: { value: 'hi' } });

    expect(await screen.findByText('आज आप क्या उगा रहे हैं?')).toBeInTheDocument();
    expect(localStorage.getItem('kv-ui-language')).toBe('hi');
    expect(
      screen.getByPlaceholderText('फसल, मिट्टी, कीट या सिंचाई के बारे में पूछें...')
    ).toBeInTheDocument();
  });
});
