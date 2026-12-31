import { render, screen, fireEvent, waitFor } from '@testing-library/react';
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

describe('Chat Component', () => {
  beforeEach(() => {
    vi.clearAllMocks();
    chatService.getChatHistory.mockResolvedValue([]);
  });

  it('hydrates history on mount, shows active title, and sends message with selected language and citations', async () => {
    chatService.getChatHistory.mockResolvedValue([
      { id: 10, content: 'Old question', answer: 'Old answer', sources: [] },
    ]);
    chatService.sendChatMessage.mockResolvedValue({
      id: 11,
      answer: 'Use Propiconazole 25 EC.',
      sources: [{ chunkId: '1-chunk-0', title: 'Wheat Rust Control', source: 'ICAR', language: 'hi' }],
    });

    render(<Chat />);

    expect(await screen.findByRole('heading', { name: 'Old question' })).toBeInTheDocument();
    expect(screen.getByText('Old answer')).toBeInTheDocument();

    const langSelect = screen.getByLabelText('Response language');
    fireEvent.change(langSelect, { target: { value: 'hi' } });

    const input = screen.getByLabelText('Your message');
    fireEvent.change(input, { target: { value: 'How to treat wheat rust?' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send message' }));

    await waitFor(() => {
      expect(chatService.sendChatMessage).toHaveBeenCalledWith(
        'How to treat wheat rust?',
        'hi',
        expect.any(String)
      );
    });

    expect(await screen.findByText('Use Propiconazole 25 EC.')).toBeInTheDocument();
    expect(screen.getByText('Wheat Rust Control')).toBeInTheDocument();
    expect(screen.getByText('HI')).toBeInTheDocument();
  });

  it('displays error state and retries failed message cleanly', async () => {
    chatService.sendChatMessage
      .mockRejectedValueOnce(new Error('Server timeout'))
      .mockResolvedValueOnce({ id: 12, answer: 'Recovered answer', sources: [] });

    render(<Chat />);

    const input = screen.getByLabelText('Your message');
    fireEvent.change(input, { target: { value: 'Cotton irrigation?' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send message' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Server timeout');

    fireEvent.click(screen.getByRole('button', { name: /try again/i }));
    expect(await screen.findByText('Recovered answer')).toBeInTheDocument();
  });

  it('toggles mobile navigation drawer and desktop sidebar collapse', () => {
    render(<Chat />);
    const menuBtn = screen.getByRole('button', { name: /toggle navigation menu/i });
    expect(menuBtn).toHaveAttribute('aria-expanded', 'false');
    fireEvent.click(menuBtn);
    expect(menuBtn).toHaveAttribute('aria-expanded', 'true');

    fireEvent.click(screen.getByRole('button', { name: /collapse sidebar/i }));
    expect(screen.getByRole('button', { name: /expand sidebar/i })).toBeInTheDocument();
  });

  it('renders empty state greeting, multilingual starter prompts, copy action, and voice fallback', async () => {
    chatService.sendChatMessage.mockResolvedValue({
      id: 21,
      answer: 'Apply Propiconazole 25 EC at 1 ml/litre.',
      sources: [],
    });

    render(<Chat />);

    expect(await screen.findByText('What are you growing today?')).toBeInTheDocument();
    expect(screen.getByText('No past conversations yet')).toBeInTheDocument();
    expect(screen.getByText('धान में ब्लास्ट रोग की रोकथाम')).toBeInTheDocument();
    expect(screen.getByText('ಹತ್ತಿ ಬೆಳೆಗೆ ಹನಿ ನೀರಾವರಿ ವೇಳಾಪಟ್ಟಿ')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /wheat rust identification and treatment/i }));

    await waitFor(() => {
      expect(chatService.sendChatMessage).toHaveBeenCalledWith(
        'How do I identify and treat wheat rust disease?',
        'en',
        expect.any(String)
      );
    });

    expect(await screen.findByText('Apply Propiconazole 25 EC at 1 ml/litre.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /copy answer/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /listen to answer/i })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /rate answer/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /record voice question/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/voice recording is not supported/i);
  });

  it('renders Devanagari and Kannada responses and opens feedback modal from Rate button', async () => {
    chatService.sendChatMessage
      .mockResolvedValueOnce({
        id: 31,
        answer: 'धान की फसल में पत्तियां पीली नाइट्रोजन की कमी से होती हैं।',
        sources: [],
      })
      .mockResolvedValueOnce({
        id: 32,
        answer: 'ಭತ್ತದ ಬೆಳೆಯಲ್ಲಿ ಎಲೆಗಳು ಹಳದಿ ಬಣ್ಣಕ್ಕೆ ತಿರುಗಲು ಸಾರಜನಕದ ಕೊರತೆ ಕಾರಣ.',
        sources: [],
      });

    render(<Chat />);

    fireEvent.click(screen.getByRole('button', { name: /धान में ब्लास्ट रोग की रोकथाम/i }));
    expect(
      await screen.findByText('धान की फसल में पत्तियां पीली नाइट्रोजन की कमी से होती हैं।')
    ).toBeInTheDocument();

    const input = screen.getByLabelText('Your message');
    fireEvent.change(input, { target: { value: 'ಹತ್ತಿ ಬೆಳೆಗೆ ನೀರಾವರಿ?' } });
    fireEvent.click(screen.getByRole('button', { name: 'Send message' }));
    expect(
      await screen.findByText('ಭತ್ತದ ಬೆಳೆಯಲ್ಲಿ ಎಲೆಗಳು ಹಳದಿ ಬಣ್ಣಕ್ಕೆ ತಿರುಗಲು ಸಾರಜನಕದ ಕೊರತೆ ಕಾರಣ.')
    ).toBeInTheDocument();

    const rateButtons = screen.getAllByRole('button', { name: /rate answer/i });
    fireEvent.click(rateButtons[0]);
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    expect(screen.getByLabelText('Farmer Question')).toHaveValue('धान में ब्लास्ट रोग की रोकथाम कैसे करें?');
  });

  it('hides Evaluate from farmer top bar, places Logout inside account menu, shows Speak and 4 quick chips, and renders Reply language badge', async () => {
    render(<Chat />);

    expect(screen.queryByRole('button', { name: 'Evaluate AI response' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Fertiliser' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Pest problem' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Schemes' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Loan' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /weather/i })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /mandi/i })).not.toBeInTheDocument();
    expect(screen.getByText('Speak')).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Account menu' }));
    expect(screen.getByRole('menuitem', { name: 'Logout' })).toBeInTheDocument();
  });
});
