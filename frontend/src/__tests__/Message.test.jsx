import { fireEvent, render, screen } from '@testing-library/react';
import Message from '../components/Message';
import { LanguageProvider } from '../i18n/LanguageContext';

function renderWithProvider(ui) {
  return render(<LanguageProvider>{ui}</LanguageProvider>);
}

describe('Message structured formatting', () => {
  it('shows short summary first, expands on See details, and renders urgent 72-hour + 14447 callout', () => {
    const content = [
      '### Summary',
      'Apply **Propiconazole 25 EC** at `1 ml/litre` for *leaf blight* control.',
      '',
      '**Application Steps:**',
      '1. Mix chemical evenly in clean water.',
      '2. Spray during cool morning hours.',
      '  - Cover both leaf surfaces.',
      '',
      '| Crop | Dose | Interval |',
      '| --- | --- | --- |',
      '| Rice | 1 ml/L | 15 days |',
      '',
      '> Precaution: Avoid spraying just before heavy rain. Report crop loss within 72 hours via helpline 14447.',
    ].join('\n');

    renderWithProvider(
      <Message
        message={{
          id: 'm1',
          role: 'assistant',
          content,
          sources: [],
        }}
      />
    );

    expect(screen.getByRole('heading', { name: 'Summary' })).toBeInTheDocument();
    expect(screen.getByText('Propiconazole 25 EC').tagName).toBe('STRONG');
    expect(screen.getByRole('link', { name: /call 14447/i })).toHaveAttribute('href', 'tel:14447');

    // Expand details
    fireEvent.click(screen.getByRole('button', { name: /see details/i }));
    expect(screen.getByRole('heading', { name: 'Application Steps' })).toBeInTheDocument();
    expect(screen.getByText('1 ml/litre').tagName).toBe('CODE');
    expect(screen.getByText('leaf blight').tagName).toBe('EM');
    expect(screen.getByText('1.')).toBeInTheDocument();
    expect(screen.getByText('Cover both leaf surfaces.')).toBeInTheDocument();
    expect(screen.getByRole('table')).toBeInTheDocument();
    expect(screen.getByText('15 days')).toBeInTheDocument();
    expect(screen.getAllByText(/Avoid spraying just before heavy rain\./i).length).toBeGreaterThanOrEqual(1);
  });
});
