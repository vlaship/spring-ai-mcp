/**
 * Safe, framework-free Markdown-to-DOM renderer.
 * Builds DOM nodes exclusively with createElement / createTextNode (never innerHTML).
 */
export function renderSafeMarkdown(content: string): DocumentFragment {
  const fragment = document.createDocumentFragment();
  if (!content) {
    return fragment;
  }

  const trimmedContent = content.trim();
  if (
    (trimmedContent.startsWith('{') && trimmedContent.endsWith('}')) ||
    (trimmedContent.startsWith('[') && trimmedContent.endsWith(']'))
  ) {
    try {
      const parsed: unknown = JSON.parse(trimmedContent);
      if (parsed && typeof parsed === 'object') {
        fragment.appendChild(createCodeBlock(JSON.stringify(parsed, null, 2)));
        return fragment;
      }
    } catch {
      // Fall through to standard Markdown rendering when not valid JSON.
    }
  }

  const lines = content.replace(/\r\n?/g, '\n').split('\n');
  let i = 0;

  while (i < lines.length) {
    const line = lines[i] ?? '';
    const trimmed = line.trim();

    if (!trimmed) {
      i += 1;
      continue;
    }

    // Fenced code block
    if (trimmed.startsWith('```')) {
      const codeLines: string[] = [];
      i += 1;
      while (i < lines.length && !(lines[i] ?? '').trim().startsWith('```')) {
        codeLines.push(lines[i] ?? '');
        i += 1;
      }
      if (i < lines.length) {
        i += 1; // skip closing fence
      }
      fragment.appendChild(createCodeBlock(codeLines.join('\n')));
      continue;
    }

    // Heading (# through ####)
    const headingMatch = /^(#{1,4})\s+(.+)$/.exec(trimmed);
    if (headingMatch && headingMatch[2]) {
      const heading = document.createElement('h4');
      heading.className = 'md-heading';
      appendInlineNodes(heading, headingMatch[2].trim());
      fragment.appendChild(heading);
      i += 1;
      continue;
    }

    // Pipe table (header row + separator row + optional body rows)
    const nextLine = lines[i + 1]?.trim() ?? '';
    if (isPipeRow(trimmed) && isTableSeparator(nextLine)) {
      const tableWrap = document.createElement('div');
      tableWrap.className = 'md-table-wrap';
      const table = document.createElement('table');
      table.className = 'md-table';

      const thead = document.createElement('thead');
      const headerTr = document.createElement('tr');
      splitPipeCells(trimmed).forEach((cell) => {
        const th = document.createElement('th');
        appendInlineNodes(th, cell);
        headerTr.appendChild(th);
      });
      thead.appendChild(headerTr);
      table.appendChild(thead);

      i += 2; // skip header + separator
      const tbody = document.createElement('tbody');
      while (i < lines.length && isPipeRow((lines[i] ?? '').trim())) {
        const rowTr = document.createElement('tr');
        splitPipeCells((lines[i] ?? '').trim()).forEach((cell) => {
          const td = document.createElement('td');
          appendInlineNodes(td, cell);
          rowTr.appendChild(td);
        });
        tbody.appendChild(rowTr);
        i += 1;
      }
      if (tbody.childNodes.length > 0) {
        table.appendChild(tbody);
      }
      tableWrap.appendChild(table);
      fragment.appendChild(tableWrap);
      continue;
    }

    // Unordered list
    if (/^[-*]\s+/.test(trimmed)) {
      const ul = document.createElement('ul');
      ul.className = 'md-list';
      while (i < lines.length) {
        const itemMatch = /^[-*]\s+(.+)$/.exec((lines[i] ?? '').trim());
        if (!itemMatch || !itemMatch[1]) {
          break;
        }
        const li = document.createElement('li');
        appendInlineNodes(li, itemMatch[1]);
        ul.appendChild(li);
        i += 1;
      }
      fragment.appendChild(ul);
      continue;
    }

    // Ordered list
    if (/^\d+\.\s+/.test(trimmed)) {
      const ol = document.createElement('ol');
      ol.className = 'md-list';
      while (i < lines.length) {
        const itemMatch = /^\d+\.\s+(.+)$/.exec((lines[i] ?? '').trim());
        if (!itemMatch || !itemMatch[1]) {
          break;
        }
        const li = document.createElement('li');
        appendInlineNodes(li, itemMatch[1]);
        ol.appendChild(li);
        i += 1;
      }
      fragment.appendChild(ol);
      continue;
    }

    // Paragraph (consume consecutive non-special lines)
    const paraLines: string[] = [];
    while (i < lines.length) {
      const current = lines[i] ?? '';
      const currentTrimmed = current.trim();
      if (
        !currentTrimmed ||
        currentTrimmed.startsWith('```') ||
        /^#{1,4}\s+/.test(currentTrimmed) ||
        /^[-*]\s+/.test(currentTrimmed) ||
        /^\d+\.\s+/.test(currentTrimmed) ||
        (isPipeRow(currentTrimmed) && isTableSeparator(lines[i + 1]?.trim() ?? ''))
      ) {
        break;
      }
      paraLines.push(current);
      i += 1;
    }

    const p = document.createElement('p');
    p.className = 'md-p';
    paraLines.forEach((paraLine, idx) => {
      if (idx > 0) {
        p.appendChild(document.createElement('br'));
      }
      appendInlineNodes(p, paraLine);
    });
    fragment.appendChild(p);
  }

  return fragment;
}

function createCodeBlock(codeText: string): HTMLElement {
  const wrap = document.createElement('div');
  wrap.className = 'md-code-wrap';

  const copyBtn = document.createElement('button');
  copyBtn.type = 'button';
  copyBtn.className = 'md-code-copy';
  copyBtn.textContent = 'Copy';
  copyBtn.setAttribute('aria-label', 'Copy code');
  copyBtn.addEventListener('click', () => {
    void navigator.clipboard?.writeText(codeText);
    copyBtn.textContent = 'Copied';
    window.setTimeout(() => {
      copyBtn.textContent = 'Copy';
    }, 1500);
  });

  const pre = document.createElement('pre');
  pre.className = 'md-code';
  const code = document.createElement('code');
  code.textContent = codeText;
  pre.appendChild(code);

  wrap.appendChild(copyBtn);
  wrap.appendChild(pre);
  return wrap;
}

function appendInlineNodes(parent: HTMLElement, text: string): void {
  const tokenPattern = /(`[^`]+`|\*\*[^*]+\*\*|\*[^*]+\*)/g;
  let lastIndex = 0;
  let match: RegExpExecArray | null;

  while ((match = tokenPattern.exec(text)) !== null) {
    if (match.index > lastIndex) {
      parent.appendChild(document.createTextNode(text.slice(lastIndex, match.index)));
    }
    const token = match[0];
    if (token.startsWith('`') && token.endsWith('`') && token.length >= 2) {
      const code = document.createElement('code');
      code.className = 'md-inline-code';
      code.textContent = token.slice(1, -1);
      parent.appendChild(code);
    } else if (token.startsWith('**') && token.endsWith('**') && token.length >= 4) {
      const strong = document.createElement('strong');
      strong.textContent = token.slice(2, -2);
      parent.appendChild(strong);
    } else if (token.startsWith('*') && token.endsWith('*') && token.length >= 2) {
      const em = document.createElement('em');
      em.textContent = token.slice(1, -1);
      parent.appendChild(em);
    }
    lastIndex = tokenPattern.lastIndex;
  }

  if (lastIndex < text.length) {
    parent.appendChild(document.createTextNode(text.slice(lastIndex)));
  }
}

function isPipeRow(line: string): boolean {
  return line.includes('|') && line.replace(/\|/g, '').trim().length > 0;
}

function isTableSeparator(line: string): boolean {
  if (!line.includes('|')) {
    return false;
  }
  const cells = splitPipeCells(line);
  return cells.length > 0 && cells.every((cell) => /^:?-{2,}:?$/.test(cell));
}

function splitPipeCells(line: string): string[] {
  const stripped = line.replace(/^\|/, '').replace(/\|$/, '');
  return stripped.split('|').map((cell) => cell.trim());
}
