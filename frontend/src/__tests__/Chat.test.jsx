import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import Chat from '../components/Chat';
import * as chatService from '../services/chatService';

vi.mock('../services/chatService', async () => {
  const actual = await vi.importActual('../services/chatService');
  return {
    ...actual,
    getChatHistory: vi.fn(),
    sendChatMessage: vi.fn(),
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
      expect(chatService.sendChatMessage).toHaveBeenCalledWith('How to treat wheat rust?', 'hi');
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
        'en'
      );
    });

    expect(await screen.findByText('Apply Propiconazole 25 EC at 1 ml/litre.')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /copy answer/i })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: /record voice question/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/voice recording is not supported/i);
  });
});
