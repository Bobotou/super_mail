import { describe, expect, it } from 'vitest';
import {
  applyPolish,
  canApplyPolish,
  captureEditorVersion,
  undoPolish,
  type EditorSnapshot,
  type PolishResponse,
} from './aiComposeState';

describe('aiComposeState', () => {
  it('rejects a polish result after either exact editor representation changes', () => {
    const requestVersion = captureEditorVersion('原始正文', '<p>原始正文</p>');

    expect(canApplyPolish(requestVersion, captureEditorVersion('原始正文', '<p>原始正文</p>'))).toBe(true);
    expect(canApplyPolish(requestVersion, captureEditorVersion('原始正文已编辑', '<p>原始正文已编辑</p>'))).toBe(false);
    expect(canApplyPolish(requestVersion, captureEditorVersion('原始正文', '<p><strong>原始正文</strong></p>'))).toBe(false);
  });

  it('preserves exactly one original snapshot when polish is applied', () => {
    const original: EditorSnapshot = {
      bodyText: '原始 正文\n第二行',
      bodyHtml: '<p>原始&nbsp;正文</p><p>第二行<br></p>',
    };
    const response: PolishResponse = {
      bodyText: '润色正文\n第二行',
      bodyHtml: '<p><strong>润色正文</strong></p><p>第二行</p>',
      changeNotes: ['调整语气'],
    };

    expect(applyPolish(original, response)).toEqual({
      original,
      polished: {
        bodyText: response.bodyText,
        bodyHtml: response.bodyHtml,
      },
    });
  });

  it('undoes to the exact original HTML and text snapshot', () => {
    const original: EditorSnapshot = {
      bodyText: '原始  正文\n',
      bodyHtml: '<div>原始&nbsp; 正文</div><div><br></div>',
    };
    const application = applyPolish(original, {
      bodyText: '润色正文',
      bodyHtml: '<p>润色正文</p>',
      changeNotes: [],
    });

    expect(undoPolish(application)).toEqual(original);
    expect(undoPolish(application)).not.toBe(original);
  });
});
