import { describe, expect, it } from 'vitest';
import { createMessageDocument } from '../htmlMessageDocument';

describe('createMessageDocument', () => {
  it('adds a restrictive policy while allowing remote report images', () => {
    const document = createMessageDocument('<html><head></head><body><table><tr><td>日报</td></tr></table></body></html>');

    expect(document).toContain("script-src 'none'");
    expect(document).toContain("img-src http: https: data:");
    expect(document).toContain("form-action 'none'");
    expect(document).toContain('<table><tr><td>日报</td></tr></table>');
  });
});
