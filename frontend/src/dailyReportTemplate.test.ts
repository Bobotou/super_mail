import { describe, expect, it } from 'vitest';
import { createDailyReportDraft } from './dailyReportTemplate';

describe('createDailyReportDraft', () => {
  it('creates the fixed daily report template using the Shanghai calendar date', () => {
    expect(createDailyReportDraft(new Date('2026-07-15T16:30:00.000Z'))).toEqual({
      to: '986947429@qq.com',
      cc: '',
      bcc: '',
      subject: '技术中心-综合一部-韩明飞-2026.07.16 日小结',
      bodyText: '于铭，您好：\n\n本日完成的工作如下：\n\n',
      bodyHtml: '<p>于铭，您好：</p><p><br></p><p>本日完成的工作如下：</p><p><br></p>',
    });
  });
});
