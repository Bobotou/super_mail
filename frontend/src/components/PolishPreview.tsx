import { CircleAlert, Sparkles } from 'lucide-react';
import { useMemo } from 'react';
import type { EditorSnapshot, PolishResponse } from '../aiComposeState';
import { htmlToText } from '../htmlToText';

const allowedTags = new Set(['p', 'br', 'strong', 'b', 'em', 'i', 'u', 'a', 'div', 'span', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'ul', 'ol', 'li', 'table', 'thead', 'tbody', 'tfoot', 'tr', 'th', 'td']);
const droppedTags = new Set(['script', 'style', 'img', 'form', 'iframe', 'object', 'embed', 'svg', 'math', 'link', 'meta']);

function isSafeHref(value: string): boolean {
  return /^(https?:|mailto:)/i.test(value.trim());
}

function sanitizePolishHtml(html: string): EditorSnapshot {
  const documentNode = new DOMParser().parseFromString(html, 'text/html');
  for (const element of Array.from(documentNode.body.querySelectorAll('*')).reverse()) {
    const tagName = element.localName.toLowerCase();
    if (!allowedTags.has(tagName)) {
      if (droppedTags.has(tagName)) element.remove();
      else element.replaceWith(...Array.from(element.childNodes));
      continue;
    }
    for (const attribute of Array.from(element.attributes)) {
      if (tagName !== 'a' || attribute.name.toLowerCase() !== 'href' || !isSafeHref(attribute.value)) {
        element.removeAttribute(attribute.name);
      } else {
        element.setAttribute('href', attribute.value.trim());
      }
    }
  }
  const bodyHtml = documentNode.body.innerHTML;
  return { bodyHtml, bodyText: htmlToText(bodyHtml) };
}

type Props = {
  response: PolishResponse;
  stale: boolean;
  onKeep: () => void;
  onApply: (safeContent: EditorSnapshot) => void;
};

export function PolishPreview({ response, stale, onKeep, onApply }: Props) {
  const safeContent = useMemo(() => sanitizePolishHtml(response.bodyHtml), [response.bodyHtml]);
  return <aside className="polish-preview" aria-label="AI 润色预览">
    <header><span><Sparkles size={17} />润色预览</span><small>确认后才会替换正文</small></header>
    {stale && <p className="polish-stale" role="alert"><CircleAlert size={16} />正文已发生变化，请重新生成</p>}
    <div className="polish-preview-content" dangerouslySetInnerHTML={{ __html: safeContent.bodyHtml }} />
    {response.changeNotes.length > 0 && <section className="polish-notes" aria-label="修改说明"><h3>修改说明</h3><ul>{response.changeNotes.map((note, index) => <li key={`${index}-${note}`}>{note}</li>)}</ul></section>}
    <footer><button type="button" className="polish-keep" onClick={onKeep}>保留原文</button><button type="button" className="polish-apply" disabled={stale} onClick={() => onApply(safeContent)}>应用润色</button></footer>
  </aside>;
}
