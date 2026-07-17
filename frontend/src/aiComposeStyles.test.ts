import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';

const aiStyles = readFileSync(new URL('./styles/ai.css', import.meta.url), 'utf8');

describe('AI compose responsive layout', () => {
  it('stacks the polish preview through common medium-width viewports', () => {
    expect(aiStyles).toContain('@media (max-width: 1320px)');
    expect(aiStyles).toMatch(/@media \(max-width: 1320px\)[\s\S]*\.compose-editor-layout\.has-preview\s*\{\s*grid-template-columns:\s*minmax\(0, 1fr\)/);
  });
});
