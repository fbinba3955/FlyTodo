/**
 * Lightweight action & scroll controllers bridging Index's root HdsNavigation title bar
 * with each of the four bottom-tab views.
 */
export class BookTabActionController {
  readonly scroller: Scroller = new Scroller()
  openBookPicker: () => void = (): void => {}
  openTagManage: () => void = (): void => {}
  toggleSearch: () => void = (): void => {}
  onSearchStateChanged: (open: boolean) => void = (_open: boolean): void => {}
}

export class NotesTabActionController {
  readonly scroller: Scroller = new Scroller()
  toggleSearch: () => void = (): void => {}
  refresh: () => void = (): void => {}
  onSearchStateChanged: (open: boolean) => void = (_open: boolean): void => {}
}

export class TodoTabActionController {
  readonly scroller: Scroller = new Scroller()
  toggleSearch: () => void = (): void => {}
  openBookFilter: () => void = (): void => {}
  openCreateTodo: () => void = (): void => {}
  onSearchStateChanged: (open: boolean) => void = (_open: boolean): void => {}
}

export class MeTabActionController {
  readonly scroller: Scroller = new Scroller()
}
