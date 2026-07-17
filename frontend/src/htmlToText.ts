const blockTags = new Set([
  'p', 'div', 'h1', 'h2', 'h3', 'h4', 'h5', 'h6', 'li', 'ul', 'ol',
  'section', 'article', 'header', 'footer', 'blockquote', 'table', 'thead', 'tbody', 'tfoot',
]);
const skippedTags = new Set(['script', 'style', 'noscript', 'template', 'svg', 'math', 'head']);
const tableRowBreak = '\uE000';

function renderChildren(node: Node): string {
  return Array.from(node.childNodes, renderNode).join('');
}

function renderNode(node: Node): string {
  if (node.nodeType === 3) return (node.nodeValue || '').replace(/[\s\u00a0]+/g, ' ');
  if (!(node instanceof Element)) return '';

  const tagName = node.localName.toLowerCase();
  if (skippedTags.has(tagName)) return '';
  if (tagName === 'br') return '\n';
  if (tagName === 'tr') {
    const cells = Array.from(node.children).filter(child => ['th', 'td'].includes(child.localName.toLowerCase()));
    return cells.length > 0 ? `${cells.map(renderTableCell).join('\t')}${tableRowBreak}` : `${renderChildren(node)}${tableRowBreak}`;
  }

  const content = renderChildren(node);
  return blockTags.has(tagName) ? `\n${content}\n` : content;
}

function renderTableCell(cell: Element): string {
  return renderChildren(cell)
    .replace(/ +/g, ' ')
    .replace(/ *\n */g, ' ')
    .replace(/ +/g, ' ')
    .trim();
}

export function htmlToText(html: string): string {
  const documentNode = new DOMParser().parseFromString(html, 'text/html');
  let text = renderChildren(documentNode.body)
    .replace(/ +/g, ' ')
    .replace(/ *\t */g, '\t')
    .replace(/ *\n */g, '\n')
    .replace(/\n+/g, '\n')
    .replace(new RegExp(`${tableRowBreak} +`, 'g'), tableRowBreak)
    .replace(new RegExp(`${tableRowBreak}\\n`, 'g'), tableRowBreak)
    .replace(/^[ \n]+|[ \n]+$/g, '');
  const endsWithTableRow = text.endsWith(tableRowBreak);
  text = text.replaceAll(tableRowBreak, '\n');
  return endsWithTableRow ? text.slice(0, -1) : text;
}
