import { renderToStaticMarkup } from 'react-dom/server';
import { describe, expect, it } from 'vitest';
import { Toast } from './Toast';

describe('Toast', () => {
  it('uses the explicit error variant instead of inferring from message text', () => {
    const markup = renderToStaticMarkup(<Toast message="操作未完成" variant="error" onClose={() => undefined} />);

    expect(markup).toContain('toast-error');
    expect(markup).toContain('role="alert"');
  });
});
