import { describe, expect, it, vi } from 'vitest';
import {
  filterAcceptedAttachments,
  renderAttachmentChips,
  resolveAttachmentMime,
} from '../../src/chat-attachments.js';
import { CSS_CLASSES } from '../../src/constants.js';

function namedFile(name: string, type = ''): File {
  return Object.assign(new Blob(['x'], { type }), { name }) as File;
}

describe('chat-attachments', () => {
  it('resolves blank MIME from extension', () => {
    expect(resolveAttachmentMime({ name: 'a.webp', type: '' })).toBe('image/webp');
    expect(resolveAttachmentMime({ name: 'a.pdf', type: '' })).toBe('application/pdf');
    expect(resolveAttachmentMime({ name: 'a.png', type: 'image/png; charset=binary' })).toBe('image/png');
    expect(resolveAttachmentMime({ name: 'a.txt', type: '' })).toBeNull();
  });

  it('caps accepted attachments at three and skips unsupported types', () => {
    const existing = [namedFile('1.png', 'image/png')];
    const incoming = [
      namedFile('bad.txt', 'text/plain'),
      namedFile('2.webp', ''),
      namedFile('3.pdf', ''),
      namedFile('4.png', 'image/png'),
    ];

    const result = filterAcceptedAttachments(existing, incoming, 3);

    expect(result.map((file) => file.name)).toEqual(['1.png', '2.webp', '3.pdf']);
  });

  it('renders chips and removes on click without touching other DOM', () => {
    const host = document.createElement('div');
    const onRemove = vi.fn();
    const pendingCard = document.createElement('div');
    pendingCard.id = 'confirmation-card';
    document.body.append(host, pendingCard);

    renderAttachmentChips(host, [{ name: 'holdings.png' }], onRemove);

    expect(host.hidden).toBe(false);
    expect(host.querySelector(`.${CSS_CLASSES.attachmentChip}`)?.textContent).toContain('holdings.png');
    host.querySelector(`.${CSS_CLASSES.attachmentChipRemove}`)?.dispatchEvent(new Event('click'));
    expect(onRemove).toHaveBeenCalledWith(0);
    expect(document.getElementById('confirmation-card')).toBe(pendingCard);
  });
});
