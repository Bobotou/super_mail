import type { ComposeDraft } from './components/ComposePanel';

const dateFormatter = new Intl.DateTimeFormat('zh-CN', {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
});

export function createDailyReportDraft(now = new Date()): ComposeDraft {
  const parts = Object.fromEntries(dateFormatter.formatToParts(now).map(part => [part.type, part.value]));
  const date = `${parts.year}.${parts.month}.${parts.day}`;
  return {
    to: '986947429@qq.com',
    cc: '',
    bcc: '',
    subject: `技术中心-综合一部-韩明飞-${date} 日小结`,
    bodyText: '于铭，您好：\n\n本日完成的工作如下：\n\n',
    bodyHtml: '<p>于铭，您好：</p><p><br></p><p>本日完成的工作如下：</p><p><br></p>',
  };
}
