import { FormEvent } from 'react';

type Props = { mode: 'login' | 'register'; notice: string; busy: boolean; onSubmit: (event: FormEvent<HTMLFormElement>) => void; onToggle: () => void };
export function AuthScreen({ mode, notice, busy, onSubmit, onToggle }: Props) {
  return <main className="auth"><section><div className="wordmark">超级<span>邮箱</span></div><p className="eyebrow">你的私人邮件工作台</p><h1>{mode === 'login' ? '欢迎回来。' : '开始收拢邮件。'}</h1><p>把常用邮箱安静地收在一处。</p><form onSubmit={onSubmit}><label>邮箱地址<input required name="email" type="email" autoComplete="email" /></label><label>密码<input required name="password" type="password" minLength={12} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} /></label>{notice && <div className="notice">{notice}</div>}<button className="primary" disabled={busy} type="submit">{busy ? '请稍候…' : mode === 'login' ? '登录' : '创建账号'}</button><button className="link" type="button" onClick={onToggle}>{mode === 'login' ? '注册新账号' : '已有账号，去登录'}</button></form></section></main>;
}
