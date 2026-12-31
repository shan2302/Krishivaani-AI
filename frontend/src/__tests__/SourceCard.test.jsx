import { render, screen, fireEvent } from '@testing-library/react';
import SourceCard from '../components/SourceCard';
import SourceList from '../components/SourceList';

describe('SourceCard and SourceList', () => {
  it('renders citation title, language badge, category, page, score, and safe external link', () => {
    render(
      <SourceCard
        index={1}
        item={{
          title: 'Wheat Rust Control',
          source: 'ICAR Guide',
          language: 'hi',
          category: 'pest-control',
          page: 12,
          score: 0.89,
          excerpt: 'Spray Propiconazole 25 EC.',
          sourceUrl: 'https://icar.org.in/wheat',
        }}
      />
    );

    expect(screen.getByText('Wheat Rust Control')).toBeInTheDocument();
    expect(screen.getByText('HI')).toBeInTheDocument();
    expect(screen.getByText('pest-control')).toBeInTheDocument();
    expect(screen.getByText('Page 12')).toBeInTheDocument();
    expect(screen.getByText('89% match')).toBeInTheDocument();
    const link = screen.getByRole('link', { name: /view original source/i });
    expect(link).toHaveAttribute('href', 'https://icar.org.in/wheat');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
  });

  it('omits page and blocks unsafe javascript URLs gracefully', () => {
    render(
      <SourceCard
        index={2}
        item={{
          title: 'Soil Health Card',
          sourceUrl: 'javascript:alert(1)',
        }}
      />
    );

    expect(screen.getByText('Soil Health Card')).toBeInTheDocument();
    expect(screen.queryByText(/Page /i)).not.toBeInTheDocument();
    expect(screen.queryByRole('link')).not.toBeInTheDocument();
  });

  it('toggles SourceList visibility and returns null when empty', () => {
    const { container } = render(<SourceList sources={[]} />);
    expect(container).toBeEmptyDOMElement();

    render(
      <SourceList
        sources={[
          { chunkId: 'c-1', title: 'Drip Irrigation', source: 'TNAU' },
          { chunkId: 'c-2', title: 'Paddy Blast', source: 'ICAR' },
        ]}
      />
    );

    const toggle = screen.getByRole('button', { name: /sources \(2\)/i });
    expect(toggle).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByRole('list')).toBeInTheDocument();
    expect(screen.getByText('Drip Irrigation')).toBeInTheDocument();

    fireEvent.click(toggle);
    expect(toggle).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByRole('list')).not.toBeInTheDocument();
    expect(screen.getByText(/checked:/i)).toBeInTheDocument();
  });
});
