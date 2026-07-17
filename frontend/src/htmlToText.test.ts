// @vitest-environment jsdom
import { describe, expect, it } from 'vitest';
import { htmlToText } from './htmlToText';

describe('htmlToText', () => {
  it('preserves block, break, numbering hierarchy, and table boundaries', () => {
    expect(htmlToText(`
      <h1>项目计划</h1>
      <p>第一段<br>段内换行</p>
      <div>1. 一级安排<div>1.1 上线时间</div><div>1.2 回滚方案</div></div>
      <ol><li>负责人</li><li>复核人</li></ol>
      <table>
        <tr><th>事项</th><th>人员</th></tr>
        <tr><td>发布</td><td>小王</td></tr>
      </table>
    `)).toBe([
      '项目计划',
      '第一段',
      '段内换行',
      '1. 一级安排',
      '1.1 上线时间',
      '1.2 回滚方案',
      '负责人',
      '复核人',
      '事项\t人员',
      '发布\t小王',
    ].join('\n'));
  });

  it('normalizes source whitespace without joining adjacent block levels', () => {
    expect(htmlToText('<p>  开头&nbsp; 内容  </p>\r\n<div>2. 第二层</div><div>2.1 子层</div>'))
      .toBe('开头 内容\n2. 第二层\n2.1 子层');
  });

  it('normalizes whitespace across inline boundaries without inventing Chinese spacing', () => {
    expect(htmlToText('<p>  Alpha <span> beta </span><strong> gamma</strong>  </p><div><span>你</span><span>好</span></div>'))
      .toBe('Alpha beta gamma\n你好');
  });

  it('preserves empty table columns and treats block content inside a cell as cell content', () => {
    expect(htmlToText('<table><tr><td></td><td><p>A</p></td><td><div>B</div></td><td></td></tr><tr><th colspan="2">C</th><th>D</th></tr></table>'))
      .toBe('\tA\tB\t\nC\tD');
  });

  it('keeps a single empty cell empty while retaining row boundaries around it', () => {
    expect(htmlToText('<table><tr><td>A</td></tr><tr><td></td></tr><tr><td>B</td></tr></table>'))
      .toBe('A\n\nB');
  });
});
