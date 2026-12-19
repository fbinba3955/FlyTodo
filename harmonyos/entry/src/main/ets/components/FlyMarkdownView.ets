import { common, Want } from '@kit.AbilityKit'
import { AppStateStore } from '../services/AppStateStore'

/**
 * Lightweight native ArkUI Markdown renderer for FlyTodo AI summaries and notes.
 * Supports headings (H1-H4), bold, italic, strikethrough, inline code, fenced code blocks,
 * Markdown/bare URLs (clickable in preview), bullet/numbered/checkbox lists,
 * blockquotes, horizontal rules, Markdown tables, and long-press copy in preview mode.
 */

const VIEW_DATA_ACTION: string = 'ohos.want.action.viewData'
const BROWSABLE_ENTITY: string = 'entity.system.browsable'
const BARE_URL_PATTERN: RegExp = /^(?:https?:\/\/|www\.)[^\s<>"'`\u4E00-\u9FFF\u3000-\u303F\uFF00-\uFFEF]+/i
const ANGLE_URL_PATTERN: RegExp = /^<(https?:\/\/[^\s<>]+)>/i

interface InlineSegment {
  text: string
  isBold: boolean
  isCode: boolean
  isItalic: boolean
  isStrike: boolean
  isLink: boolean
  url: string
}

interface MarkdownBlock {
  kind: string // 'heading' | 'paragraph' | 'bullet' | 'ordered' | 'checkbox' | 'quote' | 'codeblock' | 'table' | 'divider'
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
  @Prop selectable: boolean = true

  private isInteractive(): boolean {
    return this.selectable && !this.compact
  }

  private getCopyOption(): CopyOptions {
    return this.isInteractive() ? CopyOptions.LocalDevice : CopyOptions.None
  }

  private normalizeUrl(raw: string): string {
    const trimmed = raw.trim()
    if (/^www\./i.test(trimmed)) {
      return `https://${trimmed}`
    }
    return trimmed
  }

  private countChar(str: string, target: string): number {
    let count = 0
    for (let i = 0; i < str.length; i++) {
      if (str.charAt(i) === target) {
        count += 1
      }
    }
    return count
  }

  private trimTrailingUrlPunctuation(raw: string): string {
    let end = raw.length
    while (end > 0) {
      const ch = raw.charAt(end - 1)
      let shouldTrim = false
      if (ch === '.' || ch === ',' || ch === ';' || ch === ':' || ch === '!' || ch === '?') {
        shouldTrim = true
      } else if (ch === ')') {
        const sub = raw.substring(0, end)
        shouldTrim = this.countChar(sub, ')') > this.countChar(sub, '(')
      } else if (ch === ']') {
        const sub = raw.substring(0, end)
        shouldTrim = this.countChar(sub, ']') > this.countChar(sub, '[')
      } else if (ch === '}') {
        const sub = raw.substring(0, end)
        shouldTrim = this.countChar(sub, '}') > this.countChar(sub, '{')
      }
      if (shouldTrim) {
        end -= 1
      } else {
        break
      }
    }
    return raw.substring(0, end)
  }

  private isValidUrlBoundary(prevChar: string): boolean {
    if (prevChar.length === 0) {
      return true
    }
    return !/[A-Za-z0-9/@]/.test(prevChar)
  }

  private openExternalUrl(rawUrl: string): void {
    const normalized = this.normalizeUrl(rawUrl)
    if (normalized.length === 0) {
      return
    }
    try {
      const context = this.getUIContext().getHostContext() as common.UIAbilityContext
      const wantWithEntity: Want = {
        action: VIEW_DATA_ACTION,
        entities: [BROWSABLE_ENTITY],
        uri: normalized
      }
      void context.startAbility(wantWithEntity).catch((): void => {
        const fallbackWant: Want = {
          action: VIEW_DATA_ACTION,
          uri: normalized
        }
        void context.startAbility(fallbackWant).catch((): void => {
          AppStateStore.getInstance().showToast('无法打开外部浏览器')
        })
      })
    } catch (_err) {
      AppStateStore.getInstance().showToast('无法打开外部浏览器')
    }
  }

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

      // Fenced code block
      if (trimmed.startsWith('```')) {
        const codeLines: string[] = []
        i += 1
        while (i < lines.length && !lines[i].trim().startsWith('```')) {
          codeLines.push(lines[i])
          i += 1
        }
        if (i < lines.length) {
          i += 1
        }
        blocks.push({ kind: 'codeblock', level: 0, checked: false, orderLabel: '', text: codeLines.join('\n'), rows: [] })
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
        segments.push({
          text: plainBuf,
          isBold: false,
          isCode: false,
          isItalic: false,
          isStrike: false,
          isLink: false,
          url: ''
        })
        plainBuf = ''
      }
    }

    while (idx < text.length) {
      const ch = text.charAt(idx)

      // Inline code `...`
      if (ch === '`') {
        const end = text.indexOf('`', idx + 1)
        if (end > idx + 1) {
          flushPlain()
          segments.push({
            text: ` ${text.substring(idx + 1, end)} `,
            isBold: false,
            isCode: true,
            isItalic: false,
            isStrike: false,
            isLink: false,
            url: ''
          })
          idx = end + 1
          continue
        }
      }

      // Markdown link [label](url)
      if (ch === '[') {
        const closeBracket = text.indexOf(']', idx + 1)
        if (closeBracket > idx + 1 && closeBracket + 1 < text.length && text.charAt(closeBracket + 1) === '(') {
          const closeParen = text.indexOf(')', closeBracket + 2)
          if (closeParen > closeBracket + 2) {
            const rawUrl = text.substring(closeBracket + 2, closeParen).trim()
            if (rawUrl.length > 0) {
              flushPlain()
              segments.push({
                text: text.substring(idx + 1, closeBracket),
                isBold: false,
                isCode: false,
                isItalic: false,
                isStrike: false,
                isLink: true,
                url: this.normalizeUrl(rawUrl)
              })
              idx = closeParen + 1
              continue
            }
          }
        }
      }

      // Angle autolink <https://...>
      if (ch === '<') {
        const angleMatch = ANGLE_URL_PATTERN.exec(text.substring(idx))
        if (angleMatch && angleMatch[1]) {
          flushPlain()
          const rawUrl = angleMatch[1]
          segments.push({
            text: rawUrl,
            isBold: false,
            isCode: false,
            isItalic: false,
            isStrike: false,
            isLink: true,
            url: this.normalizeUrl(rawUrl)
          })
          idx += angleMatch[0].length
          continue
        }
      }

      // Bare URL https://... / http://... / www....
      if ((ch === 'h' || ch === 'H' || ch === 'w' || ch === 'W') &&
        this.isValidUrlBoundary(idx > 0 ? text.charAt(idx - 1) : '')) {
        const urlMatch = BARE_URL_PATTERN.exec(text.substring(idx))
        if (urlMatch && urlMatch[0]) {
          const cleaned = this.trimTrailingUrlPunctuation(urlMatch[0])
          if (cleaned.length > 7) {
            flushPlain()
            segments.push({
              text: cleaned,
              isBold: false,
              isCode: false,
              isItalic: false,
              isStrike: false,
              isLink: true,
              url: this.normalizeUrl(cleaned)
            })
            idx += cleaned.length
            continue
          }
        }
      }

      // Bold **...** or __...__
      if (idx + 1 < text.length && ((ch === '*' && text.charAt(idx + 1) === '*') || (ch === '_' && text.charAt(idx + 1) === '_'))) {
        const delim = text.substring(idx, idx + 2)
        const end = text.indexOf(delim, idx + 2)
        if (end > idx + 2) {
          flushPlain()
          segments.push({
            text: text.substring(idx + 2, end),
            isBold: true,
            isCode: false,
            isItalic: false,
            isStrike: false,
            isLink: false,
            url: ''
          })
          idx = end + 2
          continue
        }
      }

      // Strikethrough ~~...~~
      if (ch === '~' && idx + 1 < text.length && text.charAt(idx + 1) === '~') {
        const end = text.indexOf('~~', idx + 2)
        if (end > idx + 2) {
          flushPlain()
          segments.push({
            text: text.substring(idx + 2, end),
            isBold: false,
            isCode: false,
            isItalic: false,
            isStrike: true,
            isLink: false,
            url: ''
          })
          idx = end + 2
          continue
        }
      }

      // Italic *...*
      if (ch === '*' && idx + 1 < text.length && text.charAt(idx + 1) !== ' ' && text.charAt(idx + 1) !== '*') {
        const end = text.indexOf('*', idx + 1)
        if (end > idx + 1 && text.charAt(end - 1) !== ' ') {
          flushPlain()
          segments.push({
            text: text.substring(idx + 1, end),
            isBold: false,
            isCode: false,
            isItalic: true,
            isStrike: false,
            isLink: false,
            url: ''
          })
          idx = end + 1
          continue
        }
      }

      plainBuf += ch
      idx += 1
    }
    flushPlain()
    return segments
  }

  @Builder
  private buildRichLine(
    text: string,
    baseSize: number,
    baseColor: ResourceColor,
    strike: boolean = false,
    boldDefault: boolean = false
  ) {
    Text() {
      ForEach(this.parseInline(text), (seg: InlineSegment, _segIdx: number) => {
        if (seg.isCode) {
          Span(seg.text)
            .fontSize(Math.max(12, baseSize - 1))
            .fontColor($r('app.color.code_pill_text'))
            .fontWeight(FontWeight.Medium)
            .textBackgroundStyle({
              color: $r('app.color.code_pill_bg'),
              radius: 5
            })
        } else if (seg.isLink) {
          Span(seg.text)
            .fontSize(baseSize)
            .fontColor($r('app.color.accent_blue'))
            .fontWeight(boldDefault ? FontWeight.Bold : FontWeight.Regular)
            .decoration({ type: TextDecorationType.Underline, color: $r('app.color.accent_blue') })
            .onClick((): void => {
              if (this.isInteractive()) {
                this.openExternalUrl(seg.url)
              }
            })
        } else if (seg.isBold) {
          Span(seg.text)
            .fontSize(baseSize)
            .fontWeight(FontWeight.Bold)
            .fontColor($r('app.color.color_text_primary'))
        } else if (seg.isStrike) {
          Span(seg.text)
            .fontSize(baseSize)
            .fontColor($r('app.color.color_text_tertiary'))
            .decoration({ type: TextDecorationType.LineThrough, color: $r('app.color.color_text_tertiary') })
        } else if (seg.isItalic) {
          Span(seg.text)
            .fontSize(baseSize)
            .fontStyle(FontStyle.Italic)
            .fontColor(baseColor)
        } else {
          Span(seg.text)
            .fontSize(baseSize)
            .fontWeight(boldDefault ? FontWeight.Bold : FontWeight.Regular)
            .fontColor(baseColor)
        }
      }, (seg: InlineSegment, segIdx: number) => `seg_${segIdx}_${seg.isLink ? seg.url : seg.text.length}`)
    }
    .lineHeight(baseSize + 8)
    .decoration({ type: strike ? TextDecorationType.LineThrough : TextDecorationType.None })
    .copyOption(this.getCopyOption())
    .width('100%')
  }

  build() {
    Column({ space: this.compact ? 4 : 8 }) {
      ForEach(this.parseBlocks(this.content), (block: MarkdownBlock, idx: number) => {
        if (block.kind === 'heading') {
          Column() {
            this.buildRichLine(
              block.text,
              block.level <= 2 ? (this.compact ? 15 : 17) : (this.compact ? 14 : 15),
              $r('app.color.color_text_primary'),
              false,
              true
            )
          }
          .width('100%')
          .margin({ top: idx === 0 ? 0 : 4 })
        } else if (block.kind === 'codeblock') {
          Scroll() {
            Text(block.text)
              .fontSize(12.5)
              .lineHeight(18)
              .fontColor($r('app.color.color_text_primary'))
              .copyOption(this.getCopyOption())
          }
          .scrollable(ScrollDirection.Horizontal)
          .scrollBar(BarState.Off)
          .align(Alignment.Start)
          .width('100%')
          .padding(10)
          .borderRadius(10)
          .backgroundColor($r('app.color.bg_subtle'))
          .border({ width: 1, color: $r('app.color.color_divider') })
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
                  Column() {
                    this.buildRichLine(
                      cell,
                      12.5,
                      rowIdx === 0 ? $r('app.color.color_text_primary') : $r('app.color.color_text_secondary'),
                      false,
                      rowIdx === 0
                    )
                  }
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
      }, (block: MarkdownBlock, idx: number) => `blk_${idx}_${block.kind}_${block.text.length}`)
    }
    .width('100%')
    .alignItems(HorizontalAlign.Start)
  }
}
