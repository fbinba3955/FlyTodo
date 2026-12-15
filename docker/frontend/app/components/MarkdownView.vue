<template>
  <!-- 经过严格 HTML 转义后生成的安全结构化 Markdown 视图 -->
  <div class="md-view" :class="{ compact }" v-html="renderedHtml" />
</template>

<script setup lang="ts">
const props = withDefaults(
  defineProps<{
    content: string
    compact?: boolean
  }>(),
  {
    content: '',
    compact: false,
  },
)

function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;')
}

function renderInline(raw: string): string {
  // 先保护行内代码，避免内部符号被二次替换
  const codeTokens: string[] = []
  let text = escapeHtml(raw).replace(/`([^`\n]+)`/g, (_m, code: string) => {
    const idx = codeTokens.length
    codeTokens.push(`<code>${code}</code>`)
    return `\u0000CODE${idx}\u0000`
  })

  // 安全外链 [label](https://...)
  text = text.replace(
    /\[([^\]]+)\]\((https?:\/\/[^\s)]+)\)/g,
    '<a href="$2" target="_blank" rel="noopener noreferrer">$1</a>',
  )
  // 粗体 / 斜体 / 删除线
  text = text.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
  text = text.replace(/__([^_]+)__/g, '<strong>$1</strong>')
  text = text.replace(/~~([^~]+)~~/g, '<del>$1</del>')
  text = text.replace(/(^|[\s(（])\*([^*\n]+)\*(?=[\s).,，。；：）]|$)/g, '$1<em>$2</em>')

  // 还原行内代码
  text = text.replace(/\u0000CODE(\d+)\u0000/g, (_m, idx: string) => codeTokens[Number(idx)] || '')
  return text
}

function isTableSeparator(line: string): boolean {
  const trimmed = line.trim()
  if (!trimmed.includes('|')) return false
  return /^\|?(\s*:?-{2,}:?\s*\|)+\s*:?-{2,}:?\s*\|?$/.test(trimmed)
}

function splitTableCells(line: string): string[] {
  const trimmed = line.trim().replace(/^\|/, '').replace(/\|$/, '')
  return trimmed.split('|').map(cell => cell.trim())
}

function markdownToSafeHtml(source: string): string {
  const normalized = (source || '').replace(/\r\n?/g, '\n').trim()
  if (!normalized) return ''

  const lines = normalized.split('\n')
  const out: string[] = []
  let i = 0

  while (i < lines.length) {
    const line = lines[i] ?? ''
    const trimmed = line.trim()

    // 空行跳过
    if (!trimmed) {
      i++
      continue
    }

    // 围栏代码块 ```
    if (trimmed.startsWith('```')) {
      const codeLines: string[] = []
      i++
      while (i < lines.length && !(lines[i] ?? '').trim().startsWith('```')) {
        codeLines.push(lines[i] ?? '')
        i++
      }
      if (i < lines.length) i++
      out.push(`<pre><code>${escapeHtml(codeLines.join('\n'))}</code></pre>`)
      continue
    }

    // 分割线 --- / ***
    if (/^(-{3,}|\*{3,}|_{3,})$/.test(trimmed)) {
      out.push('<hr />')
      i++
      continue
    }

    // 标题 # ~ ####
    const headingMatch = trimmed.match(/^(#{1,4})\s+(.+)$/)
    if (headingMatch) {
      const level = Math.min(4, Math.max(2, (headingMatch[1]?.length || 2) + 1))
      out.push(`<h${level}>${renderInline(headingMatch[2] || '')}</h${level}>`)
      i++
      continue
    }

    // 表格
    if (
      trimmed.includes('|') &&
      i + 1 < lines.length &&
      isTableSeparator(lines[i + 1] ?? '')
    ) {
      const headers = splitTableCells(trimmed)
      i += 2
      const bodyRows: string[][] = []
      while (i < lines.length && (lines[i] ?? '').trim().includes('|')) {
        bodyRows.push(splitTableCells(lines[i] ?? ''))
        i++
      }
      const thead = `<thead><tr>${headers.map(h => `<th>${renderInline(h)}</th>`).join('')}</tr></thead>`
      const tbody = bodyRows.length
        ? `<tbody>${bodyRows
            .map(row => `<tr>${headers.map((_h, idx) => `<td>${renderInline(row[idx] || '')}</td>`).join('')}</tr>`)
            .join('')}</tbody>`
        : ''
      out.push(`<div class="md-table-wrap"><table>${thead}${tbody}</table></div>`)
      continue
    }

    // 引用块 >
    if (trimmed.startsWith('>')) {
      const quoteLines: string[] = []
      while (i < lines.length && (lines[i] ?? '').trim().startsWith('>')) {
        quoteLines.push((lines[i] ?? '').trim().replace(/^>\s?/, ''))
        i++
      }
      out.push(`<blockquote>${quoteLines.map(l => renderInline(l)).join('<br />')}</blockquote>`)
      continue
    }

    // 无序列表 - / * / •（兼容手动输入的 - [ ] / - [x] 勾选语法）
    if (/^[-*•]\s+/.test(trimmed)) {
      const items: string[] = []
      let hasTaskItem = false
      while (i < lines.length && /^[-*•]\s+/.test((lines[i] ?? '').trim())) {
        const rawItem = (lines[i] ?? '').trim().replace(/^[-*•]\s+/, '')
        const taskMatch = rawItem.match(/^\[( |x|X)\]\s+(.+)$/)
        if (taskMatch) {
          hasTaskItem = true
          const checked = (taskMatch[1] || '').toLowerCase() === 'x'
          items.push(
            `<li class="md-task${checked ? ' is-done' : ''}"><span class="md-task-box">${checked ? '✓' : ''}</span><span>${renderInline(taskMatch[2] || '')}</span></li>`,
          )
        }
        else {
          items.push(`<li>${renderInline(rawItem)}</li>`)
        }
        i++
      }
      out.push(`<ul${hasTaskItem ? ' class="md-task-list"' : ''}>${items.join('')}</ul>`)
      continue
    }

    // 有序列表 1.
    if (/^\d+[.)]\s+/.test(trimmed)) {
      const items: string[] = []
      while (i < lines.length && /^\d+[.)]\s+/.test((lines[i] ?? '').trim())) {
        items.push((lines[i] ?? '').trim().replace(/^\d+[.)]\s+/, ''))
        i++
      }
      out.push(`<ol>${items.map(it => `<li>${renderInline(it)}</li>`).join('')}</ol>`)
      continue
    }

    // 普通段落（合并连续非特殊文本行）
    const paraLines: string[] = []
    while (i < lines.length) {
      const cur = (lines[i] ?? '').trim()
      if (
        !cur ||
        cur.startsWith('```') ||
        cur.startsWith('>') ||
        /^#{1,4}\s+/.test(cur) ||
        /^[-*•]\s+/.test(cur) ||
        /^\d+[.)]\s+/.test(cur) ||
        /^(-{3,}|\*{3,}|_{3,})$/.test(cur) ||
        (cur.includes('|') && i + 1 < lines.length && isTableSeparator(lines[i + 1] ?? ''))
      ) {
        break
      }
      paraLines.push(cur)
      i++
    }
    if (paraLines.length > 0) {
      out.push(`<p>${paraLines.map(l => renderInline(l)).join('<br />')}</p>`)
    }
  }

  return out.join('')
}

const renderedHtml = computed(() => markdownToSafeHtml(props.content))
</script>

<style scoped>
.md-view {
  font-size: 13.5px;
  line-height: 1.72;
  color: var(--ink-2);
  word-break: break-word;
}

.md-view.compact {
  font-size: 12.5px;
  line-height: 1.65;
}

.md-view :deep(p) {
  margin: 0 0 8px;
}

.md-view :deep(p:last-child),
.md-view :deep(ul:last-child),
.md-view :deep(ol:last-child),
.md-view :deep(pre:last-child),
.md-view :deep(blockquote:last-child),
.md-view :deep(.md-table-wrap:last-child) {
  margin-bottom: 0;
}

.md-view :deep(h2),
.md-view :deep(h3),
.md-view :deep(h4) {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
  margin: 10px 0 5px;
  line-height: 1.4;
}

.md-view :deep(h2:first-child),
.md-view :deep(h3:first-child),
.md-view :deep(h4:first-child) {
  margin-top: 0;
}

.md-view.compact :deep(h2),
.md-view.compact :deep(h3),
.md-view.compact :deep(h4) {
  font-size: 12px;
  margin: 7px 0 4px;
}

.md-view :deep(strong) {
  font-weight: 600;
  color: var(--ink-1);
}

.md-view :deep(ul),
.md-view :deep(ol) {
  margin: 4px 0 8px;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.md-view :deep(li) {
  padding-left: 2px;
}

.md-view :deep(li::marker) {
  color: var(--ink-3);
}

.md-view :deep(ul.md-task-list) {
  list-style: none;
  padding-left: 0;
}

.md-view :deep(li.md-task) {
  display: flex;
  align-items: flex-start;
  gap: 7px;
  padding-left: 0;
}

.md-view :deep(li.md-task.is-done) {
  color: var(--ink-3);
  text-decoration: line-through;
}

.md-view :deep(.md-task-box) {
  width: 14px;
  height: 14px;
  margin-top: 4px;
  border-radius: 4px;
  border: 1.5px solid var(--chk-border);
  display: inline-grid;
  place-items: center;
  font-size: 9px;
  line-height: 1;
  flex-shrink: 0;
}

.md-view :deep(li.md-task.is-done .md-task-box) {
  background: var(--btn-bg);
  border-color: var(--btn-bg);
  color: var(--btn-ink);
}

.md-view :deep(code) {
  font-family: var(--mono);
  font-size: 0.9em;
  padding: 1px 5px;
  border-radius: 5px;
  background: var(--bg-hover);
  color: var(--ink-1);
}

.md-view :deep(pre) {
  margin: 8px 0;
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--bg-surface);
  border: 1px solid var(--line);
  overflow-x: auto;
}

.md-view :deep(pre code) {
  padding: 0;
  background: transparent;
  font-size: 12px;
}

.md-view :deep(blockquote) {
  margin: 6px 0;
  padding: 4px 10px;
  border-left: 2px solid var(--line-strong);
  color: var(--ink-3);
}

.md-view :deep(hr) {
  border: none;
  border-top: 1px solid var(--line);
  margin: 10px 0;
}

.md-view :deep(a) {
  color: var(--accent-blue);
  text-decoration: underline;
  text-underline-offset: 2px;
}

.md-view :deep(.md-table-wrap) {
  overflow-x: auto;
  margin: 8px 0;
}

.md-view :deep(table) {
  width: 100%;
  border-collapse: collapse;
  font-size: 12px;
}

.md-view :deep(th),
.md-view :deep(td) {
  text-align: left;
  padding: 6px 10px;
  border-bottom: 1px solid var(--line);
}

.md-view :deep(th) {
  font-weight: 600;
  color: var(--ink-1);
  background: var(--bg-hover);
}
</style>
