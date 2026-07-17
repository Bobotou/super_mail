import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';

const toastStyles = readFileSync(new URL('./styles/toast.css', import.meta.url), 'utf8');
const panelStyles = readFileSync(new URL('./styles/panels.css', import.meta.url), 'utf8');

describe('compose dock and toast layout contract', () => {
  it('keeps desktop toast above the dock and preserves safe-area insets', () => {
    expect(panelStyles).toMatch(/\.compose-dock\s*\{[^}]*right:\s*calc\(24px \+ env\(safe-area-inset-right\)\)[^}]*bottom:\s*calc\(24px \+ env\(safe-area-inset-bottom\)\)/);
    expect(toastStyles).toMatch(/\.toast\s*\{[^}]*right:\s*calc\(24px \+ env\(safe-area-inset-right\)\)[^}]*bottom:\s*calc\(24px \+ env\(safe-area-inset-bottom\)\)/);
    expect(toastStyles).toMatch(/\.workspace\.has-compose-dock \.toast\s*\{\s*bottom:\s*calc\(98px \+ env\(safe-area-inset-bottom\)\);?\s*\}/);
  });

  it('keeps mobile toast above the full-width dock and preserves safe-area insets', () => {
    expect(panelStyles).toMatch(/@media \(max-width: 760px\)[\s\S]*\.compose-dock\s*\{[^}]*right:\s*calc\(12px \+ env\(safe-area-inset-right\)\)[^}]*bottom:\s*calc\(12px \+ env\(safe-area-inset-bottom\)\)/);
    expect(toastStyles).toMatch(/@media\s*\(max-width:\s*760px\)[\s\S]*\.toast\s*\{[^}]*right:\s*calc\(16px \+ env\(safe-area-inset-right\)\)[^}]*bottom:\s*calc\(16px \+ env\(safe-area-inset-bottom\)\)/);
    expect(toastStyles).toMatch(/@media\s*\(max-width:\s*760px\)[\s\S]*\.workspace\.has-compose-dock \.toast\s*\{\s*bottom:\s*calc\(86px \+ env\(safe-area-inset-bottom\)\);?\s*\}/);
  });
});
