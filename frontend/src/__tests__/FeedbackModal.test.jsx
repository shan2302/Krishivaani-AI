import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import FeedbackModal from '../components/FeedbackModal';
import * as chatService from '../services/chatService';

vi.mock('../services/chatService', async () => {
  const actual = await vi.importActual('../services/chatService');
  return {
    ...actual,
    submitEvaluationFeedback: vi.fn(),
  };
});

describe('FeedbackModal', () => {
  beforeEach(() => {
    vi.clearAllMocks();
  });

  it('submits structured user evaluation feedback and shows confirmation', async () => {
    chatService.submitEvaluationFeedback.mockResolvedValue({ id: 1 });

    render(
      <FeedbackModal
        isOpen
        initialData={{
          questionId: 42,
          query: 'How to treat wheat rust?',
          answer: 'Apply Propiconazole 25 EC at 1 ml/litre.',
          language: 'en',
        }}
        onClose={vi.fn()}
      />
    );

    fireEvent.click(screen.getByRole('checkbox'));
    fireEvent.change(screen.getByLabelText(/reviewer notes/i), {
      target: { value: 'Clear ICAR dosage' },
    });
    fireEvent.click(screen.getByRole('button', { name: /submit evaluation/i }));

    await waitFor(() => {
      expect(chatService.submitEvaluationFeedback).toHaveBeenCalledWith(
        expect.objectContaining({
          questionId: 42,
          query: 'How to treat wheat rust?',
          answer: 'Apply Propiconazole 25 EC at 1 ml/litre.',
          language: 'en',
          accuracyRating: 5,
          relevanceRating: 5,
          languageQualityRating: 5,
          hallucinationObserved: true,
          comments: 'Clear ICAR dosage',
        })
      );
    });

    expect(await screen.findByRole('status')).toHaveTextContent(/evaluation feedback recorded/i);
  });
});
