import { CheckCircle2, CircleAlert, LoaderCircle, X } from 'lucide-react';
import type { ToastVariant } from '../types';

type Props = { message: string; variant: ToastVariant; busy?: boolean; onClose: () => void };

export function Toast({ message, variant, busy = false, onClose }: Props) {
  if (!message) return null;
  return <div className={`toast toast-${variant}`} role={variant === 'error' ? 'alert' : 'status'}>
    {busy ? <LoaderCircle className="spin" size={17} /> : variant === 'error' ? <CircleAlert size={17} /> : <CheckCircle2 size={17} />}
    <span>{message}</span>
    {!busy && <button title="关闭提示" onClick={onClose}><X size={15} /></button>}
  </div>;
}
