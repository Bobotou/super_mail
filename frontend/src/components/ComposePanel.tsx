import { Bold, Italic, Link, List, ListOrdered, LoaderCircle, Send, Sparkles, Underline, Undo2, X } from 'lucide-react';
import { FormEvent, useEffect, useRef, useState } from 'react';
import {
  applyPolish,
  canApplyPolish,
  captureEditorVersion,
  undoPolish,
  type EditorSnapshot,
  type PolishApplication,
  type PolishPreviewState,
  type PolishResponse,
} from '../aiComposeState';
import { htmlToText } from '../htmlToText';
import { PolishPreview } from './PolishPreview';

export type ComposeDraft = { to: string; cc: string; bcc: string; subject: string; bodyText: string; bodyHtml: string };
export type PolishDraft = Pick<ComposeDraft, 'subject' | 'bodyText' | 'bodyHtml'>;
export type ComposeDraftMeta = { subject: string; dirty: boolean };

type Props = {
  from: string;
  busy: boolean;
  aiBusy: boolean;
  minimized: boolean;
  restoring: boolean;
  onDiscard: () => void;
  onSent: () => void;
  onMetaChange: (meta: ComposeDraftMeta) => void;
  onSend: (draft: ComposeDraft) => Promise<boolean>;
  onPolish: (draft: PolishDraft) => Promise<PolishResponse | null>;
  initialDraft: ComposeDraft | null;
  draftKey: number;
};

export function ComposePanel({ from, busy, aiBusy, minimized, restoring, onDiscard, onSent, onMetaChange, onSend, onPolish, initialDraft, draftKey }: Props) {
  const form = useRef<HTMLFormElement>(null);
  const editor = useRef<HTMLDivElement>(null);
  const writtenSnapshot = useRef<EditorSnapshot | null>(null);
  const [expanded, setExpanded] = useState(false);
  const [preview, setPreview] = useState<PolishPreviewState | null>(null);
  const [undoLevel, setUndoLevel] = useState<PolishApplication | null>(null);
  const [editorVersion, setEditorVersion] = useState(() => captureEditorVersion('', ''));

  useEffect(() => {
    if (!form.current || !editor.current) return;
    const draft = initialDraft ?? { to: '', cc: '', bcc: '', subject: '', bodyText: '', bodyHtml: '' };
    for (const name of ['to', 'cc', 'bcc', 'subject'] as const) {
      const input = form.current.elements.namedItem(name) as HTMLInputElement | null;
      if (input) input.value = draft[name];
    }
    writeEditor({ bodyText: draft.bodyText, bodyHtml: draft.bodyHtml });
    setExpanded(Boolean(draft.cc || draft.bcc));
    setPreview(null);
    setUndoLevel(null);
    onMetaChange({ subject: draft.subject, dirty: Object.values(draft).some(value => value.trim()) });
    editor.current.focus();
    const selection = window.getSelection();
    if (selection) {
      const range = document.createRange();
      range.selectNodeContents(editor.current);
      range.collapse(false);
      selection.removeAllRanges();
      selection.addRange(range);
    }
  }, [draftKey]);

  const readEditor = (): EditorSnapshot => {
    const node = editor.current;
    if (!node) return { bodyText: '', bodyHtml: '' };
    if (writtenSnapshot.current?.bodyHtml === node.innerHTML) return { ...writtenSnapshot.current };
    writtenSnapshot.current = null;
    return { bodyText: htmlToText(node.innerHTML), bodyHtml: node.innerHTML };
  };
  const dispatchEditorInput = () => editor.current?.dispatchEvent(new Event('input', { bubbles: true }));
  const writeEditor = (snapshot: EditorSnapshot) => {
    if (!editor.current) return;
    editor.current.innerHTML = snapshot.bodyHtml;
    writtenSnapshot.current = {
      bodyHtml: editor.current.innerHTML,
      bodyText: htmlToText(editor.current.innerHTML),
    };
    dispatchEditorInput();
  };
  const command = (name: string, value?: string) => {
    editor.current?.focus();
    document.execCommand(name, false, value);
  };
  const syncMeta = () => {
    if (!form.current) return;
    const data = new FormData(form.current);
    const values = ['to', 'cc', 'bcc', 'subject'].map(name => String(data.get(name) || '').trim());
    const snapshot = readEditor();
    setEditorVersion(captureEditorVersion(snapshot.bodyText, snapshot.bodyHtml));
    onMetaChange({ subject: values[3], dirty: values.some(Boolean) || Boolean(snapshot.bodyText.trim()) });
  };
  const submit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    const data = new FormData(event.currentTarget);
    const snapshot = readEditor();
    const sent = await onSend({
      to: String(data.get('to')),
      cc: String(data.get('cc') || ''),
      bcc: String(data.get('bcc') || ''),
      subject: String(data.get('subject')),
      bodyText: snapshot.bodyText,
      bodyHtml: snapshot.bodyHtml,
    });
    if (sent) onSent();
  };
  const requestPolish = async () => {
    if (!form.current || aiBusy) return;
    const snapshot = readEditor();
    const requestVersion = captureEditorVersion(snapshot.bodyText, snapshot.bodyHtml);
    setEditorVersion(requestVersion);
    setPreview(null);
    const data = new FormData(form.current);
    const response = await onPolish({ subject: String(data.get('subject') || ''), ...snapshot });
    if (response) setPreview({ response, requestVersion });
  };
  const applyPreview = (safeContent: EditorSnapshot) => {
    if (!preview) return;
    const original = readEditor();
    const currentVersion = captureEditorVersion(original.bodyText, original.bodyHtml);
    if (!canApplyPolish(preview.requestVersion, currentVersion)) return;
    const safeResponse = { ...preview.response, ...safeContent };
    const application = applyPolish(original, safeResponse);
    writeEditor(application.polished);
    setUndoLevel(application);
    setPreview(null);
  };
  const undoLastPolish = () => {
    if (!undoLevel) return;
    writeEditor(undoPolish(undoLevel));
    setUndoLevel(null);
  };
  const previewStale = preview ? !canApplyPolish(preview.requestVersion, editorVersion) : false;

  return <section className={`compose-view ${minimized ? 'is-minimized' : 'is-expanded'} ${restoring ? 'is-restoring' : ''} ${preview ? 'has-polish-preview' : ''}`} aria-hidden={minimized} inert={minimized}>
    <header className="compose-header"><div><span className="section-kicker">新邮件</span><h1>写邮件</h1></div><button className="quiet-button" title="关闭写信" onClick={onDiscard}><X size={19} /></button></header>
    <form ref={form} className="compose-form" onSubmit={submit} onInput={syncMeta}>
      <div className="sender-line"><span>发件账号</span><strong>{from || '请先选择邮箱账号'}</strong></div>
      <div className="address-line"><label htmlFor="to">收件人</label><input id="to" name="to" type="email" required autoFocus /><button type="button" onClick={() => setExpanded(true)}>抄送 / 密送</button></div>
      <div className="optional-addresses" hidden={!expanded}><div><label htmlFor="cc">抄送</label><input id="cc" name="cc" type="email" /></div><div><label htmlFor="bcc">密送</label><input id="bcc" name="bcc" type="email" /></div></div>
      <div className="subject-line"><label htmlFor="subject">主题</label><input id="subject" name="subject" required /></div>
      <div className={`compose-editor-layout ${preview ? 'has-preview' : ''}`}>
        <div className="editor-shell">
          <div className="editor-toolbar" role="toolbar" aria-label="正文格式">
            <button type="button" title="加粗" onClick={() => command('bold')}><Bold size={17} /></button>
            <button type="button" title="斜体" onClick={() => command('italic')}><Italic size={17} /></button>
            <button type="button" title="下划线" onClick={() => command('underline')}><Underline size={17} /></button>
            <span />
            <button type="button" title="项目列表" onClick={() => command('insertUnorderedList')}><List size={17} /></button>
            <button type="button" title="编号列表" onClick={() => command('insertOrderedList')}><ListOrdered size={17} /></button>
            <button type="button" title="插入链接" onClick={() => { const url = window.prompt('输入链接地址'); if (url) command('createLink', url); }}><Link size={17} /></button>
            <span />
            <button type="button" className="ai-polish-button" title="AI 润色" aria-label={aiBusy ? 'AI 正在润色' : 'AI 润色'} disabled={aiBusy} onClick={() => void requestPolish()}>{aiBusy ? <LoaderCircle className="spin" size={17} /> : <Sparkles size={17} />}</button>
            {undoLevel && <button type="button" className="undo-polish-button" title="撤销润色" aria-label="撤销润色" onClick={undoLastPolish}><Undo2 size={17} /><span>撤销润色</span></button>}
          </div>
          <div ref={editor} className="rich-editor" contentEditable role="textbox" aria-label="邮件正文" aria-multiline="true" data-placeholder="写下邮件内容…" />
        </div>
        {preview && <PolishPreview response={preview.response} stale={previewStale} onKeep={() => setPreview(null)} onApply={applyPreview} />}
      </div>
      <footer className="compose-footer"><span>支持常用文本格式</span><button className="send-button" disabled={busy || !from} type="submit"><Send size={17} />{busy ? '正在发送' : '发送邮件'}</button></footer>
    </form>
  </section>;
}
