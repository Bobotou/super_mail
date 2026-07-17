export function focusTrapDestination(activeIndex: number, focusableCount: number, backwards: boolean): number | null {
  if (focusableCount <= 0) return null;
  if (backwards && activeIndex <= 0) return focusableCount - 1;
  if (!backwards && activeIndex === focusableCount - 1) return 0;
  return null;
}
