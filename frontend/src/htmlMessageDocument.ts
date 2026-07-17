const FRAME_HEAD = `<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'none'; img-src http: https: data:; style-src 'unsafe-inline' http: https:; font-src http: https: data:; object-src 'none'; frame-src 'none'; form-action 'none'; base-uri 'none'">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>html,body{margin:0;padding:0;max-width:100%;background:#fff;color:#29332f}body{overflow-wrap:anywhere}img{max-width:100%;height:auto}table{max-width:100%}</style>`;

export function createMessageDocument(html: string): string {
  if (/<head(?:\s[^>]*)?>/i.test(html)) return html.replace(/<head(\s[^>]*)?>/i, match => `${match}${FRAME_HEAD}`);
  return `<!doctype html><html><head>${FRAME_HEAD}</head><body>${html}</body></html>`;
}
