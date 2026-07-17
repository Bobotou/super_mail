import { describe, expect, it } from 'vitest';
import { composeTransition } from './composeState';

describe('composeTransition', () => {
  it('opens a new or existing draft', () => {
    expect(composeTransition('closed', 'OPEN')).toBe('expanded');
    expect(composeTransition('minimized', 'OPEN')).toBe('expanded');
  });

  it('minimizes an expanded draft when reading a message', () => {
    expect(composeTransition('expanded', 'READ_MESSAGE')).toBe('minimized');
  });

  it('does not create a draft when reading without one', () => {
    expect(composeTransition('closed', 'READ_MESSAGE')).toBe('closed');
  });

  it('restores and closes a draft', () => {
    expect(composeTransition('minimized', 'RESTORE')).toBe('expanded');
    expect(composeTransition('expanded', 'CLOSE')).toBe('closed');
    expect(composeTransition('minimized', 'CLOSE')).toBe('closed');
  });
});
