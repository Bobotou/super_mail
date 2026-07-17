import { useEffect, useRef } from 'react';
import { createMessageDocument } from '../htmlMessageDocument';

export function HtmlMessageBody({ html, title }: { html: string; title: string }) {
  const frame = useRef<HTMLIFrameElement>(null); const observer = useRef<ResizeObserver | null>(null);
  useEffect(() => () => observer.current?.disconnect(), [html]);
  const resize = () => {
    const document = frame.current?.contentDocument;
    if (!frame.current || !document) return;
    frame.current.style.height = `${Math.max(320, document.documentElement.scrollHeight, document.body.scrollHeight)}px`;
  };
  const loaded = () => {
    observer.current?.disconnect();
    resize();
    const document = frame.current?.contentDocument;
    if (!document) return;
    if ('ResizeObserver' in window) {
      observer.current = new ResizeObserver(resize);
      observer.current.observe(document.documentElement);
    }
    document.querySelectorAll('img').forEach(image => image.addEventListener('load', resize, { once: true }));
  };
  return <div className="reader-html"><iframe ref={frame} className="html-message-frame" title={`${title || '邮件'}正文`} sandbox="allow-same-origin" srcDoc={createMessageDocument(html)} onLoad={loaded} /></div>;
}
