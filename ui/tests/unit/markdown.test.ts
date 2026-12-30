import { describe, it, expect, vi } from 'vitest';
import { renderSafeMarkdown } from '../../src/markdown';

describe('renderSafeMarkdown', () => {
  it('returns an empty fragment for empty input', () => {
    const fragment = renderSafeMarkdown('');
    expect(fragment.childNodes).toHaveLength(0);
  });

  it('renders headings, paragraphs, bold, italic, and inline code', () => {
    const host = document.createElement('div');
    host.appendChild(
      renderSafeMarkdown('### Portfolio Summary\n\nUse **moderate** *allocation* with `FA01`.')
    );

    expect(host.querySelector('h4.md-heading')?.textContent).toBe('Portfolio Summary');
    const p = host.querySelector('p.md-p');
    expect(p?.querySelector('strong')?.textContent).toBe('moderate');
    expect(p?.querySelector('em')?.textContent).toBe('allocation');
    expect(p?.querySelector('code.md-inline-code')?.textContent).toBe('FA01');
  });

  it('renders unordered lists, ordered lists, fenced code blocks, and pipe tables', () => {
    const md = [
      '- First item',
      '- Second item',
      '',
      '1. Step one',
      '2. Step two',
      '',
      '```json',
      '{"ok": true}',
      '```',
      '',
      '| Ticker | Weight |',
      '| --- | --- |',
      '| VTI | 60% |',
    ].join('\n');

    const host = document.createElement('div');
    host.appendChild(renderSafeMarkdown(md));

    expect(host.querySelectorAll('ul.md-list li')).toHaveLength(2);
    expect(host.querySelectorAll('ol.md-list li')).toHaveLength(2);
    expect(host.querySelector('pre.md-code code')?.textContent).toBe('{"ok": true}');
    expect(host.querySelectorAll('table.md-table th')).toHaveLength(2);
    expect(host.querySelectorAll('table.md-table tbody td')[0]?.textContent).toBe('VTI');
  });

  it('renders HTML tags as literal text rather than executable elements', () => {
    const host = document.createElement('div');
    host.appendChild(renderSafeMarkdown('<script>alert(1)</script> **safe**'));

    expect(host.querySelector('script')).toBeNull();
    expect(host.textContent).toContain('<script>alert(1)</script>');
    expect(host.querySelector('strong')?.textContent).toBe('safe');
  });

  it('adds a Copy button to fenced code blocks', () => {
    const writeText = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue(undefined);

    const host = document.createElement('div');
    host.appendChild(renderSafeMarkdown('```json\n{"a":1}\n```'));

    const copyBtn = host.querySelector<HTMLButtonElement>('.md-code-copy')!;
    copyBtn.click();
    expect(writeText).toHaveBeenCalledWith('{"a":1}');
    expect(copyBtn.textContent).toBe('Copied');
  });

  it('pretty-prints bare JSON responses in a code block and falls back on invalid braces', () => {
    const writeText = vi.spyOn(navigator.clipboard, 'writeText').mockResolvedValue(undefined);
    const host = document.createElement('div');
    host.appendChild(renderSafeMarkdown('{"name":"get_dogs", "parameters": {"location": null}}'));

    const codeText = host.querySelector('pre.md-code code')?.textContent ?? '';
    expect(codeText).toContain('{\n  "name": "get_dogs",\n  "parameters": {\n    "location": null\n  }\n}');
    const copyBtn = host.querySelector<HTMLButtonElement>('.md-code-copy')!;
    copyBtn.click();
    expect(writeText).toHaveBeenCalledWith(codeText);

    const invalidHost = document.createElement('div');
    invalidHost.appendChild(renderSafeMarkdown('{not json}'));
    expect(invalidHost.querySelector('pre.md-code')).toBeNull();
    expect(invalidHost.querySelector('p.md-p')?.textContent).toBe('{not json}');
  });
});
