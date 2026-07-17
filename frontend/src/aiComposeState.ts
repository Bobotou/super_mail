export type EditorSnapshot = {
  bodyText: string;
  bodyHtml: string;
};

export type PolishResponse = EditorSnapshot & {
  changeNotes: string[];
};

export type PolishApplication = {
  original: EditorSnapshot;
  polished: EditorSnapshot;
};

export type PolishPreviewState = {
  response: PolishResponse;
  requestVersion: string;
};

export function captureEditorVersion(bodyText: string, bodyHtml: string): string {
  return `${bodyText.length}:${bodyHtml.length}:${bodyText}${bodyHtml}`;
}

export function canApplyPolish(requestVersion: string, currentVersion: string): boolean {
  return requestVersion === currentVersion;
}

export function applyPolish(original: EditorSnapshot, response: PolishResponse): PolishApplication {
  return {
    original: { ...original },
    polished: { bodyText: response.bodyText, bodyHtml: response.bodyHtml },
  };
}

export function undoPolish(application: PolishApplication): EditorSnapshot {
  return { ...application.original };
}
