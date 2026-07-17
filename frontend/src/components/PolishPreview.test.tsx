// @vitest-environment jsdom
import { cleanup, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { PolishPreview } from './PolishPreview';

describe('PolishPreview sanitizer', () => {
  afterEach(() => { cleanup(); vi.clearAllMocks(); });

  it('drops active and namespaced content and derives the applied text from the safe DOM', async () => {
    const onApply = vi.fn();
    render(<PolishPreview
      response={{
        bodyText: '安全正文之外的模型隐藏指令',
        bodyHtml: '<p style="color:red" onclick="danger()">安全<strong>正文</strong></p><script>script-secret</script><style>.secret{display:block}</style><a href="javascript:danger()">脚本链接</a><a href="data:text/html,danger">数据链接</a><a href="https://safe.example/path">安全链接</a><svg><text>svg-secret</text></svg><math><mi>math-secret</mi></math>',
        changeNotes: [],
      }}
      stale={false}
      onKeep={vi.fn()}
      onApply={onApply}
    />);

    const preview = screen.getByLabelText('AI 润色预览');
    const content = preview.querySelector<HTMLElement>('.polish-preview-content')!;
    expect(content.querySelector('script')).toBeNull();
    expect(content.querySelector('style')).toBeNull();
    expect(content.querySelector('svg')).toBeNull();
    expect(content.querySelector('math')).toBeNull();
    expect(content.querySelector('[style]')).toBeNull();
    expect(content.querySelector('[onclick]')).toBeNull();
    expect(content.textContent).not.toContain('script-secret');
    expect(content.textContent).not.toContain('svg-secret');
    expect(content.textContent).not.toContain('math-secret');
    expect(content.querySelector('a[href^="javascript:"]')).toBeNull();
    expect(content.querySelector('a[href^="data:"]')).toBeNull();
    expect(content.querySelector('a[href^="https:"]')?.getAttribute('href')).toBe('https://safe.example/path');

    await userEvent.click(screen.getByRole('button', { name: '应用润色' }));
    expect(onApply).toHaveBeenCalledTimes(1);
    const applied = onApply.mock.calls[0][0];
    expect(applied.bodyHtml).toBe(content.innerHTML);
    expect(applied.bodyText).toBe('安全正文\n脚本链接数据链接安全链接');
  });

  it('derives block-aware applied text from sanitized paragraphs, breaks, lists, headings, and tables', async () => {
    const onApply = vi.fn();
    render(<PolishPreview
      response={{
        bodyText: '模型提供的不可信纯文本',
        bodyHtml: '<h2>计划</h2><p>第一段<br>续行</p><div>1. 一级<div>1.1 子级</div></div><ul><li>确认</li></ul><table><tr><th>事项</th><th>人员</th></tr><tr><td>发布</td><td>小王</td></tr></table>',
        changeNotes: [],
      }}
      stale={false}
      onKeep={vi.fn()}
      onApply={onApply}
    />);

    await userEvent.click(screen.getByRole('button', { name: '应用润色' }));

    expect(onApply).toHaveBeenCalledWith(expect.objectContaining({
      bodyText: '计划\n第一段\n续行\n1. 一级\n1.1 子级\n确认\n事项\t人员\n发布\t小王',
    }));
  });
});
