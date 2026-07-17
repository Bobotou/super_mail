import { describe, expect, it } from 'vitest';
import { focusTrapDestination } from './settingsDrawerState';

describe('settings drawer focus trap', () => {
  it('wraps forward focus from the last control to the first', () => {
    expect(focusTrapDestination(3, 4, false)).toBe(0);
  });

  it('wraps backward focus from the first control to the last', () => {
    expect(focusTrapDestination(0, 4, true)).toBe(3);
  });

  it('leaves focus alone between the drawer boundaries', () => {
    expect(focusTrapDestination(1, 4, false)).toBeNull();
  });
});
