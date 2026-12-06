import { CHAT_ATTACHMENT_ACCEPT, CSS_CLASSES, MAX_CHAT_ATTACHMENTS } from './constants.js';

const ACCEPTED_TYPES = new Set(CHAT_ATTACHMENT_ACCEPT.split(','));

const EXTENSION_MIME: Record<string, string> = {
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.jpeg': 'image/jpeg',
  '.webp': 'image/webp',
  '.pdf': 'application/pdf',
};

/** Resolve MIME from File.type or filename extension when type is blank. */
export function resolveAttachmentMime(file: { readonly name?: string; readonly type?: string }): string | null {
  const typed = (file.type || '').trim().toLowerCase().split(';', 1)[0] ?? '';
  if (typed && ACCEPTED_TYPES.has(typed)) {
    return typed;
  }
  const name = (file.name || '').toLowerCase();
  const dot = name.lastIndexOf('.');
  if (dot < 0) {
    return typed && ACCEPTED_TYPES.has(typed) ? typed : null;
  }
  const ext = name.slice(dot);
  const fromExt = EXTENSION_MIME[ext];
  return fromExt && ACCEPTED_TYPES.has(fromExt) ? fromExt : null;
}

/**
 * Keep at most `max` accepted image/PDF files. Blank MIME falls back to extension
 * (matches MultimodalAttachmentService.resolveContentType).
 */
export function filterAcceptedAttachments(
  existing: readonly File[],
  incoming: readonly File[],
  max: number = MAX_CHAT_ATTACHMENTS
): File[] {
  const result = [...existing];
  for (const file of incoming) {
    if (result.length >= max) {
      break;
    }
    if (!resolveAttachmentMime(file)) {
      continue;
    }
    result.push(file);
  }
  return result;
}

export function renderAttachmentChips(
  host: HTMLElement | null,
  files: readonly { readonly name: string }[],
  onRemove: (index: number) => void
): void {
  if (!host) {
    return;
  }
  host.replaceChildren();
  if (!files.length) {
    host.hidden = true;
    return;
  }
  host.hidden = false;
  files.forEach((file, index) => {
    const chip = document.createElement('span');
    chip.className = CSS_CLASSES.attachmentChip;
    chip.append(document.createTextNode(file.name));

    const remove = document.createElement('button');
    remove.type = 'button';
    remove.className = CSS_CLASSES.attachmentChipRemove;
    remove.setAttribute('aria-label', `Remove ${file.name}`);
    remove.textContent = '×';
    remove.addEventListener('click', () => onRemove(index));

    chip.appendChild(remove);
    host.appendChild(chip);
  });
}
