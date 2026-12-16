import { render, screen } from '@testing-library/react';
import Message from '../components/Message';
import { LanguageProvider } from '../i18n/LanguageContext';

function renderWithProvider(ui) {
  return render(<LanguageProvider>{ui}</LanguageProvider>);
}

describe('Message structured formatting', () => {
  it('renders headings, bold dosages, nested bullets, numbered steps, callouts, and tables cleanly', () => {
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
      '> Precaution: Avoid spraying just before heavy rain.',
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
    expect(screen.getByRole('heading', { name: 'Application Steps' })).toBeInTheDocument();
    expect(screen.getByText('Propiconazole 25 EC').tagName).toBe('STRONG');
    expect(screen.getByText('1 ml/litre').tagName).toBe('CODE');
    expect(screen.getByText('leaf blight').tagName).toBe('EM');
    expect(screen.getByText('1.')).toBeInTheDocument();
    expect(screen.getByText('Cover both leaf surfaces.')).toBeInTheDocument();
    expect(screen.getByRole('table')).toBeInTheDocument();
    expect(screen.getByText('15 days')).toBeInTheDocument();
    expect(screen.getByText(/Avoid spraying just before heavy rain\./i)).toBeInTheDocument();
  });
});
