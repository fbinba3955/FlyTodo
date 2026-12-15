/**
 * Lightweight native ArkUI Markdown renderer for FlyTodo AI summaries and notes.
 * Supports headings (H1-H4), bold, inline code, bullet/numbered/checkbox lists,
 * blockquotes, horizontal rules, and Markdown tables.
 */

interface InlineSegment {
  text: string
  isBold: boolean
  isCode: boolean
  isItalic: boolean
}

interface MarkdownBlock {
  kind: string // 'heading' | 'paragraph' | 'bullet' | 'ordered' | 'checkbox' | 'quote' | 'table' | 'divider'
  level: number
  checked: boolean
  orderLabel: string
  text: string
  rows: string[][]
}

@Component
export struct FlyMarkdownView {
  @Prop content: string = ''
  @Prop compact: boolean = false
  @Prop maxBlocks: number = 0

  private parseBlocks(raw: string): MarkdownBlock[] {
    if (!raw || raw.trim().length === 0) {
      return []
    }
    const lines = raw.replace(/\r\n/g, '\n').split('\n')
    const blocks: MarkdownBlock[] = []
    let i = 0

    while (i < lines.length) {
      const line = lines[i]
      const trimmed = line.trim()

      if (trimmed.length === 0) {
        i += 1
        continue
      }

      // Horizontal divider
      if (trimmed === '---' || trimmed === '***' || trimmed === '___') {
        blocks.push({ kind: 'divider', level: 0, checked: false, orderLabel: '', text: '', rows: [] })
        i += 1
        continue
      }

      // Markdown table detection
      if (trimmed.startsWith('|') && trimmed.endsWith('|') && i + 1 < lines.length &&
        lines[i + 1].trim().startsWith('|') && lines[i + 1].indexOf('---') >= 0) {
        const rows: string[][] = []
        rows.push(this.splitTableRow(trimmed))
        i += 2 // skip separator line
        while (i < lines.length && lines[i].trim().startsWith('|')) {
          rows.push(this.splitTableRow(lines[i].trim()))
          i += 1
        }
        blocks.push({ kind: 'table', level: 0, checked: false, orderLabel: '', text: '', rows: rows })
        continue
      }

      // Headings
      if (trimmed.startsWith('#### ')) {
        blocks.push({ kind: 'heading', level: 4, checked: false, orderLabel: '', text: trimmed.substring(5).trim(), rows: [] })
        i += 1
        continue
      }
      if (trimmed.startsWith('### ')) {
        blocks.push({ kind: 'heading', level: 3, checked: false, orderLabel: '', text: trimmed.substring(4).trim(), rows: [] })
        i += 1
        continue
      }
      if (trimmed.startsWith('## ')) {
        blocks.push({ kind: 'heading', level: 2, checked: false, orderLabel: '', text: trimmed.substring(3).trim(), rows: [] })
        i += 1
        continue
      }
      if (trimmed.startsWith('# ')) {
        blocks.push({ kind: 'heading', level: 1, checked: false, orderLabel: '', text: trimmed.substring(2).trim(), rows: [] })
        i += 1
        continue
      }

      // Checkbox list
      if (trimmed.startsWith('- [ ] ') || trimmed.startsWith('* [ ] ')) {
        blocks.push({ kind: 'checkbox', level: 0, checked: false, orderLabel: '', text: trimmed.substring(6).trim(), rows: [] })
        i += 1
        continue
      }
      if (trimmed.startsWith('- [x] ') || trimmed.startsWith('- [X] ') ||
        trimmed.startsWith('* [x] ') || trimmed.startsWith('* [X] ')) {
        blocks.push({ kind: 'checkbox', level: 0, checked: true, orderLabel: '', text: trimmed.substring(6).trim(), rows: [] })
        i += 1
        continue
      }

      // Bullet list
      if (trimmed.startsWith('- ') || trimmed.startsWith('* ') || trimmed.startsWith('• ')) {
        blocks.push({ kind: 'bullet', level: 0, checked: false, orderLabel: '', text: trimmed.substring(2).trim(), rows: [] })
        i += 1
        continue
      }

      // Ordered list (e.g. "1. xxx")
      const dotIdx = trimmed.indexOf('. ')
      if (dotIdx > 0 && dotIdx <= 3) {
        const prefix = trimmed.substring(0, dotIdx)
        if (/^\d+$/.test(prefix)) {
          blocks.push({
            kind: 'ordered',
            level: 0,
            checked: false,
            orderLabel: `${prefix}.`,
            text: trimmed.substring(dotIdx + 2).trim(),
            rows: []
          })
          i += 1
          continue
        }
      }

      // Blockquote
      if (trimmed.startsWith('> ')) {
        blocks.push({ kind: 'quote', level: 0, checked: false, orderLabel: '', text: trimmed.substring(2).trim(), rows: [] })
        i += 1
        continue
      }

      // Regular paragraph
      blocks.push({ kind: 'paragraph', level: 0, checked: false, orderLabel: '', text: trimmed, rows: [] })
      i += 1
    }

    if (this.maxBlocks > 0 && blocks.length > this.maxBlocks) {
      return blocks.slice(0, this.maxBlocks)
    }
    return blocks
  }

  private splitTableRow(line: string): string[] {
    let body = line
    if (body.startsWith('|')) {
      body = body.substring(1)
    }
    if (body.endsWith('|')) {
      body = body.substring(0, body.length - 1)
    }
    const rawCells = body.split('|')
    const cells: string[] = []
    for (let i = 0; i < rawCells.length; i++) {
      cells.push(rawCells[i].trim())
    }
    return cells
  }

  private parseInline(text: string): InlineSegment[] {
    const segments: InlineSegment[] = []
    let idx = 0
    let plainBuf = ''

    const flushPlain = (): void => {
      if (plainBuf.length > 0) {
        segments.push({ text: plainBuf, isBold: false, isCode: false, isItalic: false })
        plainBuf = ''
      }
    }

    while (idx < text.length) {
      // Inline code `...`
      if (text.charAt(idx) === '`') {
        const end = text.indexOf('`', idx + 1)
        if (end > idx + 1) {
          flushPlain()
          segments.push({ text: ` ${text.substring(idx + 1, end)} `, isBold: false, isCode: true, isItalic: false })
          idx = end + 1
          continue
        }
      }

      // Bold **...**
      if (text.charAt(idx) === '*' && idx + 1 < text.length && text.charAt(idx + 1) === '*') {
        const end = text.indexOf('**', idx + 2)
        if (end > idx + 2) {
          flushPlain()
          segments.push({ text: text.substring(idx + 2, end), isBold: true, isCode: false, isItalic: false })
          idx = end + 2
          continue
        }
      }

      // Italic *...*
      if (text.charAt(idx) === '*') {
        const end = text.indexOf('*', idx + 1)
        if (end > idx + 1) {
          flushPlain()
          segments.push({ text: text.substring(idx + 1, end), isBold: false, isCode: false, isItalic: true })
          idx = end + 1
          continue
        }
      }

      plainBuf += text.charAt(idx)
      idx += 1
    }
    flushPlain()
    return segments
  }

  @Builder
  private buildRichLine(text: string, baseSize: number, baseColor: ResourceColor, strike: boolean = false) {
    Text() {
      ForEach(this.parseInline(text), (seg: InlineSegment, segIdx: number) => {
        if (seg.isCode) {
          Span(seg.text)
            .fontSize(Math.max(12, baseSize - 1))
            .fontColor($r('app.color.code_pill_text'))
            .fontWeight(FontWeight.Medium)
            .textBackgroundStyle({
              color: $r('app.color.code_pill_bg'),
              radius: 5
            })
        } else if (seg.isBold) {
          Span(seg.text)
            .fontSize(baseSize)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))
        } else if (seg.isItalic) {
          Span(seg.text)
            .fontSize(baseSize)
            .fontStyle(FontStyle.Italic)
            .fontColor(baseColor)
        } else {
          Span(seg.text)
            .fontSize(baseSize)
            .fontColor(baseColor)
        }
      }, (_seg: InlineSegment, segIdx: number) => `seg_${segIdx}`)
    }
    .lineHeight(baseSize + 8)
    .decoration({ type: strike ? TextDecorationType.LineThrough : TextDecorationType.None })
    .width('100%')
  }

  build() {
    Column({ space: this.compact ? 4 : 8 }) {
      ForEach(this.parseBlocks(this.content), (block: MarkdownBlock, idx: number) => {
        if (block.kind === 'heading') {
          Text(block.text)
            .fontSize(block.level <= 2 ? (this.compact ? 15 : 17) : (this.compact ? 14 : 15))
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))
            .width('100%')
            .margin({ top: idx === 0 ? 0 : 4 })
        } else if (block.kind === 'bullet') {
          Row({ space: 8 }) {
            Circle({ width: 5, height: 5 })
              .fill($r('app.color.color_brand'))
              .margin({ top: 9 })
            Column() {
              this.buildRichLine(block.text, this.compact ? 13.5 : 15, $r('app.color.color_text_secondary'))
            }
            .layoutWeight(1)
          }
          .width('100%')
          .alignItems(VerticalAlign.Top)
        } else if (block.kind === 'ordered') {
          Row({ space: 6 }) {
            Text(block.orderLabel)
              .fontSize(this.compact ? 13 : 14)
              .fontWeight(FontWeight.Medium)
              .fontColor($r('app.color.color_brand'))
              .margin({ top: 1 })
            Column() {
              this.buildRichLine(block.text, this.compact ? 13.5 : 15, $r('app.color.color_text_secondary'))
            }
            .layoutWeight(1)
          }
          .width('100%')
          .alignItems(VerticalAlign.Top)
        } else if (block.kind === 'checkbox') {
          Row({ space: 8 }) {
            SymbolGlyph(block.checked ? $r('sys.symbol.checkmark_square_fill') : $r('sys.symbol.square'))
              .fontSize(15)
              .fontColor([block.checked ? $r('app.color.color_brand') : $r('app.color.color_text_tertiary')])
              .margin({ top: 3 })
            Column() {
              this.buildRichLine(
                block.text,
                this.compact ? 13.5 : 15,
                block.checked ? $r('app.color.color_text_tertiary') : $r('app.color.color_text_secondary'),
                block.checked
              )
            }
            .layoutWeight(1)
          }
          .width('100%')
          .alignItems(VerticalAlign.Top)
        } else if (block.kind === 'quote') {
          Row({ space: 10 }) {
            Column()
              .width(3)
              .constraintSize({ minHeight: 20 })
              .backgroundColor($r('app.color.summary_bar'))
              .borderRadius(2)
            Column() {
              this.buildRichLine(block.text, this.compact ? 13 : 14, $r('app.color.color_text_secondary'))
            }
            .layoutWeight(1)
          }
          .width('100%')
          .padding({ left: 4, top: 2, bottom: 2 })
        } else if (block.kind === 'divider') {
          Divider()
            .strokeWidth(1)
            .color($r('app.color.color_divider'))
            .margin({ top: 4, bottom: 4 })
        } else if (block.kind === 'table' && block.rows.length > 0) {
          Column() {
            ForEach(block.rows, (row: string[], rowIdx: number) => {
              Row() {
                ForEach(row, (cell: string, cellIdx: number) => {
                  Text(cell)
                    .fontSize(12.5)
                    .fontWeight(rowIdx === 0 ? FontWeight.Bold : FontWeight.Regular)
                    .fontColor(rowIdx === 0 ? $r('app.color.color_text_primary') : $r('app.color.color_text_secondary'))
                    .layoutWeight(1)
                    .padding({ left: 8, right: 8, top: 6, bottom: 6 })
                }, (_c: string, cIdx: number) => `c_${rowIdx}_${cIdx}`)
              }
              .width('100%')
              .backgroundColor(rowIdx === 0 ? $r('app.color.bg_subtle') : Color.Transparent)
              .border({ width: { bottom: 1 }, color: $r('app.color.color_divider') })
            }, (_r: string[], rIdx: number) => `r_${idx}_${rIdx}`)
          }
          .width('100%')
          .border({ width: 1, color: $r('app.color.color_divider'), radius: 10 })
          .borderRadius(10)
          .clip(true)
        } else {
          this.buildRichLine(block.text, this.compact ? 13.5 : 15, $r('app.color.color_text_secondary'))
        }
      }, (_block: MarkdownBlock, idx: number) => `blk_${idx}`)
    }
    .width('100%')
    .alignItems(HorizontalAlign.Start)
  }
}
