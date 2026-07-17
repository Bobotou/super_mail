export type ComposeMode = 'closed' | 'expanded' | 'minimized';
export type ComposeEvent = 'OPEN' | 'READ_MESSAGE' | 'RESTORE' | 'CLOSE';

export function composeTransition(mode: ComposeMode, event: ComposeEvent): ComposeMode {
  switch (event) {
    case 'OPEN':
    case 'RESTORE':
      return 'expanded';
    case 'READ_MESSAGE':
      return mode === 'expanded' ? 'minimized' : mode;
    case 'CLOSE':
      return 'closed';
  }
}
