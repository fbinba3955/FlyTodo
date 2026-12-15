<script setup lang="ts">
import type {
  EventAnalyzeRequest,
  EventAnalyzeStrategy,
  EventItem,
  EventUpdateRequest,
  TagItem,
  TodoItem,
  TodoPriority,
  TodoStatus,
  TodoUpdateRequest,
} from '~/types/api'

const AUDIO_EXT_RE = /\.(mp3|wav|m4a|aac|ogg|oga|opus|webm|flac|amr)$/i

const route = useRoute()
const router = useRouter()
const { apiFetch, apiUpload, resolveAssetUrl } = useApi()
const { books, llmOptions, systemInfo, hasAvailableLlm, refreshBooks } = useAuth()
const { onEventStream } = useEventsStream()
const toast = useToast()

const eventId = computed(() => String(route.params.id || ''))

const event = ref<EventItem | null>(null)
const loading = ref(true)
const loadError = ref('')

// 文档编辑态
const form = reactive({
  title: '',
  book_id: '',
  note: '',
  ai_brief: '',
  ai_summary: '',
})
const targetBookTags = ref<TagItem[]>([])
const selectedTagIds = ref<string[]>([])
const newTags = ref<string[]>([])
const showTagPicker = ref(false)
const newTagInput = ref('')
const editingSummary = ref(false)
const editingNote = ref(false)
const savingEvent = ref(false)
const noteTextareaRef = ref<HTMLTextAreaElement | null>(null)
const tagInputRef = ref<HTMLInputElement | null>(null)

// 媒体附件
const lightboxOpen = ref(false)
const lightboxIndex = ref(0)
const uploadingImages = ref(false)
const reorderingImages = ref(false)
const deletingImageId = ref<string | null>(null)
const uploadingAudios = ref(false)
const deletingAudioId = ref<string | null>(null)
const fileInputRef = ref<HTMLInputElement | null>(null)

// 待办清单
const newTodoTitle = ref('')
const newTodoPriority = ref<TodoPriority>('medium')
const newTodoDueLocal = ref('')
const newTodoRemindLocal = ref('')
const showNewTodoOptions = ref(false)
const creatingTodo = ref(false)

const expandedTodoId = ref<string | null>(null)
const todoEditForm = reactive({
  title: '',
  description: '',
  status: 'pending' as TodoStatus,
  priority: 'medium' as TodoPriority,
  dueLocal: '',
  remindLocal: '',
})
const savingTodoId = ref<string | null>(null)

// 弹窗
const showAnalyzeModal = ref(false)
const analyzeProviderId = ref('')
const analyzeStrategy = ref<EventAnalyzeStrategy>('replace_uncompleted')
const analyzing = ref(false)

const showDeleteModal = ref(false)
const deleteLinkedTodos = ref(true)
const deletingEvent = ref(false)
const archivingEvent = ref(false)
const convertingToNote = ref(false)

const isNoteEntry = computed(() => event.value?.entry_type === 'note')

function getErrMsg(err: unknown, fallback: string): string {
  if (err instanceof Error && err.message) return err.message
  return fallback
}

function formatDateTime(value?: string | null): string {
  if (!value) return ''
  const d = new Date(value)
  if (Number.isNaN(d.getTime())) return value
  return new Intl.DateTimeFormat('zh-CN', {
    month: 'numeric',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
  }).format(d)
}

function toDatetimeLocal(iso?: string | null): string {
  if (!iso) return ''
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return ''
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

function autoResizeNote() {
  const el = noteTextareaRef.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = `${Math.max(110, el.scrollHeight)}px`
}

const maxImagesPerEvent = computed(() => systemInfo.value?.max_images_per_event || 9)

const aiStatusBadge = computed(() => {
  const ev = event.value
  if (!ev) return { label: '', cls: '' }
  if (ev.save_mode === 'raw' && ev.ai_status === 'none') {
    return { label: '原样记录', cls: 'raw' }
  }
  switch (ev.ai_status) {
    case 'pending':
      return { label: '等待 AI 分析', cls: 'processing' }
    case 'processing':
      return { label: 'AI 分析中…', cls: 'processing' }
    case 'completed':
      return { label: 'AI 已总结', cls: 'ai' }
    case 'failed':
      return { label: 'AI 分析失败', cls: 'failed' }
    default:
      return { label: '原样记录', cls: 'raw' }
  }
})

const selectedTagObjects = computed(() => {
  const map = new Map(targetBookTags.value.map(t => [t.id, t]))
  return selectedTagIds.value
    .map(id => map.get(id))
    .filter((t): t is TagItem => Boolean(t))
})

const unselectedBookTags = computed(() => {
  return targetBookTags.value.filter(t => !selectedTagIds.value.includes(t.id))
})

const doneTodoCount = computed(() => {
  return (event.value?.todos || []).filter(t => t.status === 'done').length
})

const isDirty = computed(() => {
  const ev = event.value
  if (!ev) return false
  if (form.title !== (ev.title || '')) return true
  if (form.note !== (ev.note || '')) return true
  if (form.ai_brief !== (ev.ai_brief || '')) return true
  if (form.ai_summary !== (ev.ai_summary || '')) return true
  if (form.book_id !== ev.book_id) return true
  if (newTags.value.length > 0) return true
  const origIds = [...ev.tags.map(t => t.id)].sort().join(',')
  const curIds = [...selectedTagIds.value].sort().join(',')
  return origIds !== curIds
})

async function loadTargetBookTags(bookId: string, preserveByName = false) {
  if (!bookId) {
    targetBookTags.value = []
    return
  }
  try {
    const previousNames = preserveByName
      ? new Set(
          targetBookTags.value
            .filter(t => selectedTagIds.value.includes(t.id))
            .map(t => t.name.toLowerCase()),
        )
      : null

    const list = await apiFetch<TagItem[]>(`/api/v1/books/${bookId}/tags`)
    targetBookTags.value = list

    if (preserveByName && previousNames) {
      const matchedIds: string[] = []
      const unmatchedNames: string[] = []
      const mapByLower = new Map(list.map(t => [t.name.toLowerCase(), t.id]))
      previousNames.forEach((lowerName) => {
        const hit = mapByLower.get(lowerName)
        if (hit) {
          matchedIds.push(hit)
        }
        else {
          const orig = event.value?.tags.find(t => t.name.toLowerCase() === lowerName)?.name || lowerName
          if (!newTags.value.some(n => n.toLowerCase() === lowerName)) {
            unmatchedNames.push(orig)
          }
        }
      })
      selectedTagIds.value = matchedIds
      if (unmatchedNames.length) {
        newTags.value = [...newTags.value, ...unmatchedNames]
      }
    }
  }
  catch {
    targetBookTags.value = []
  }
}

async function applyEventToForm(data: EventItem) {
  event.value = data
  form.title = data.title || ''
  form.book_id = data.book_id
  form.note = data.note || ''
  form.ai_brief = data.ai_brief || ''
  form.ai_summary = data.ai_summary || ''
  selectedTagIds.value = data.tags.map(t => t.id)
  newTags.value = []
  editingNote.value = !form.note.trim()
  await loadTargetBookTags(data.book_id, false)
  await nextTick()
  if (editingNote.value) autoResizeNote()
}

async function startEditingNote() {
  editingNote.value = true
  await nextTick()
  autoResizeNote()
  noteTextareaRef.value?.focus()
}

async function loadEvent(silent = false) {
  if (!eventId.value) return
  if (!silent) {
    loading.value = true
    loadError.value = ''
  }
  try {
    const data = await apiFetch<EventItem>(`/api/v1/events/${eventId.value}`)
    await applyEventToForm(data)
  }
  catch (err) {
    loadError.value = getErrMsg(err, '加载事件详情失败')
    if (!silent) toast.error(loadError.value)
  }
  finally {
    if (!silent) loading.value = false
  }
}

watch(
  () => eventId.value,
  () => {
    expandedTodoId.value = null
    editingSummary.value = false
    showTagPicker.value = false
    loadEvent()
  },
  { immediate: true },
)

async function handleBookChange() {
  if (!form.book_id) return
  await loadTargetBookTags(form.book_id, true)
  await saveEvent()
}

onEventStream((msg) => {
  if (msg.event_id !== eventId.value) return
  if (msg.type === 'event.ai_completed') {
    toast.success('AI 总结与待办已更新')
  }
  else if (msg.type === 'event.ai_failed') {
    toast.error(msg.ai_error ? `AI 分析失败：${msg.ai_error}` : 'AI 分析失败')
  }
  loadEvent(true)
  refreshBooks()
})

// 标签交互
function toggleTag(tagId: string) {
  if (selectedTagIds.value.includes(tagId)) {
    selectedTagIds.value = selectedTagIds.value.filter(id => id !== tagId)
  }
  else {
    selectedTagIds.value = [...selectedTagIds.value, tagId]
  }
}

async function openTagPicker() {
  showTagPicker.value = !showTagPicker.value
  if (showTagPicker.value) {
    await nextTick()
    tagInputRef.value?.focus()
  }
}

function addNewTag() {
  const cleaned = newTagInput.value.trim().replace(/^#+/, '').trim()
  if (!cleaned) return
  const existing = targetBookTags.value.find(t => t.name.toLowerCase() === cleaned.toLowerCase())
  if (existing) {
    if (!selectedTagIds.value.includes(existing.id)) {
      selectedTagIds.value = [...selectedTagIds.value, existing.id]
    }
    newTagInput.value = ''
    return
  }
  if (!newTags.value.some(t => t.toLowerCase() === cleaned.toLowerCase())) {
    newTags.value = [...newTags.value, cleaned]
  }
  newTagInput.value = ''
}

function removeNewTag(name: string) {
  newTags.value = newTags.value.filter(t => t !== name)
}

// 保存文档修改
async function saveEvent() {
  if (!event.value || savingEvent.value) return
  if (newTagInput.value.trim()) addNewTag()
  savingEvent.value = true
  try {
    const payload: EventUpdateRequest = {
      title: form.title,
      book_id: form.book_id || event.value.book_id,
      note: form.note,
      ai_brief: form.ai_brief,
      ai_summary: form.ai_summary,
      tag_ids: selectedTagIds.value,
      new_tags: newTags.value,
    }
    const updated = await apiFetch<EventItem>(`/api/v1/events/${event.value.id}`, {
      method: 'PATCH',
      body: payload,
    })
    await applyEventToForm(updated)
    editingSummary.value = false
    editingNote.value = !form.note.trim()
    showTagPicker.value = false
    await refreshBooks()
    toast.success('已保存')
  }
  catch (err) {
    toast.error(getErrMsg(err, '保存失败'))
  }
  finally {
    savingEvent.value = false
  }
}

// 键盘 Cmd/Ctrl+S 快捷保存 & 粘贴图片/音频直接追加到本篇笔记
function handleKeydown(ev: KeyboardEvent) {
  if ((ev.metaKey || ev.ctrlKey) && ev.key.toLowerCase() === 's') {
    ev.preventDefault()
    if (isDirty.value) void saveEvent()
  }
}

function handleNotePaste(ev: ClipboardEvent) {
  if (!event.value) return
  const items = ev.clipboardData?.items
  if (!items) return
  const imgFiles: File[] = []
  const audFiles: File[] = []
  for (const item of Array.from(items)) {
    if (item.kind === 'file') {
      const file = item.getAsFile()
      if (!file) continue
      if (file.type.startsWith('image/')) {
        imgFiles.push(
          file.name ? file : new File([file], `pasted-${Date.now()}.png`, { type: file.type || 'image/png' }),
        )
      }
      else if (file.type.startsWith('audio/') || AUDIO_EXT_RE.test(file.name)) {
        audFiles.push(file)
      }
    }
  }
  if (imgFiles.length > 0 || audFiles.length > 0) {
    ev.preventDefault()
    if (imgFiles.length > 0) void appendImageFiles(imgFiles)
    if (audFiles.length > 0) void onAppendAudios(audFiles)
  }
}

onMounted(() => {
  window.addEventListener('keydown', handleKeydown)
})

onUnmounted(() => {
  window.removeEventListener('keydown', handleKeydown)
})

// 图片与音频附件管理
function openImageAt(idx: number) {
  lightboxIndex.value = idx
  lightboxOpen.value = true
}

function triggerUploadImages() {
  fileInputRef.value?.click()
}

async function appendImageFiles(files: File[]) {
  if (!files.length || !event.value) return
  const remain = maxImagesPerEvent.value - event.value.images.length
  if (files.length > remain) {
    toast.error(`最多还可添加 ${Math.max(0, remain)} 张图片（上限 ${maxImagesPerEvent.value} 张）`)
    return
  }
  uploadingImages.value = true
  try {
    const fd = new FormData()
    for (const file of files) fd.append('images', file, file.name)
    event.value = await apiUpload<EventItem>(`/api/v1/events/${event.value.id}/images`, fd)
    toast.success(`已添加 ${files.length} 张图片`)
  }
  catch (err) {
    toast.error(getErrMsg(err, '上传图片失败'))
  }
  finally {
    uploadingImages.value = false
  }
}

async function onAppendImagesChange(ev: Event) {
  const input = ev.target as HTMLInputElement
  const files = input.files ? Array.from(input.files) : []
  input.value = ''
  await appendImageFiles(files)
}

async function moveImage(idx: number, direction: -1 | 1) {
  if (!event.value) return
  const imgs = [...event.value.images]
  const nextIdx = idx + direction
  if (nextIdx < 0 || nextIdx >= imgs.length) return
  const [moved] = imgs.splice(idx, 1)
  if (!moved) return
  imgs.splice(nextIdx, 0, moved)

  reorderingImages.value = true
  try {
    event.value = await apiFetch<EventItem>(`/api/v1/events/${event.value.id}/images/reorder`, {
      method: 'PATCH',
      body: { image_ids: imgs.map(i => i.id) },
    })
  }
  catch (err) {
    toast.error(getErrMsg(err, '调整顺序失败'))
  }
  finally {
    reorderingImages.value = false
  }
}

async function deleteImage(imageId: string) {
  if (!event.value) return
  if (!window.confirm('确定删除这张图片吗？删除后原图不可恢复。')) return
  deletingImageId.value = imageId
  try {
    event.value = await apiFetch<EventItem>(`/api/v1/events/${event.value.id}/images/${imageId}`, {
      method: 'DELETE',
    })
    toast.success('图片已删除')
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除图片失败'))
  }
  finally {
    deletingImageId.value = null
  }
}

async function onAppendAudios(files: File[]) {
  if (!files.length || !event.value) return
  const remain = 5 - (event.value.audios?.length || 0)
  if (files.length > remain) {
    toast.error(`最多还可添加 ${Math.max(0, remain)} 个音频附件（上限 5 个）`)
    return
  }
  uploadingAudios.value = true
  try {
    const fd = new FormData()
    for (const file of files) fd.append('audios', file, file.name)
    event.value = await apiUpload<EventItem>(`/api/v1/events/${event.value.id}/audios`, fd)
    toast.success(`已添加 ${files.length} 个音频`)
  }
  catch (err) {
    toast.error(getErrMsg(err, '上传音频失败'))
  }
  finally {
    uploadingAudios.value = false
  }
}

async function onDeleteAudio(audioId: string) {
  if (!event.value) return
  deletingAudioId.value = audioId
  try {
    event.value = await apiFetch<EventItem>(`/api/v1/events/${event.value.id}/audios/${audioId}`, {
      method: 'DELETE',
    })
    toast.success('音频已删除')
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除音频失败'))
  }
  finally {
    deletingAudioId.value = null
  }
}

// 重新 AI 分析
function openAnalyzeModal() {
  if (!hasAvailableLlm.value && llmOptions.value.length === 0) {
    toast.info('尚未配置可用大模型，请联系管理员在后台添加')
    return
  }
  const defaultOpt = llmOptions.value.find(o => o.is_default) || llmOptions.value[0]
  analyzeProviderId.value = event.value?.ai_provider_id || defaultOpt?.id || ''
  analyzeStrategy.value = 'replace_uncompleted'
  showAnalyzeModal.value = true
}

async function submitAnalyze() {
  if (!event.value) return
  analyzing.value = true
  try {
    const payload: EventAnalyzeRequest = {
      provider_id: analyzeProviderId.value || null,
      strategy: analyzeStrategy.value,
    }
    event.value = await apiFetch<EventItem>(`/api/v1/events/${event.value.id}/analyze`, {
      method: 'POST',
      body: payload,
    })
    showAnalyzeModal.value = false
    toast.success('已开始 AI 分析，完成后将自动更新')
  }
  catch (err) {
    toast.error(getErrMsg(err, '触发 AI 分析失败'))
  }
  finally {
    analyzing.value = false
  }
}

// 一键将事件转化为笔记（待办转为普通 Markdown 记录并消失）
async function convertToNote() {
  if (!event.value || convertingToNote.value || isNoteEntry.value) return
  convertingToNote.value = true
  const todoCount = event.value.todos.length
  try {
    const updated = await apiFetch<EventItem>(`/api/v1/events/${event.value.id}/convert-to-note`, {
      method: 'POST',
    })
    await applyEventToForm(updated)
    await refreshBooks()
    toast.success(
      todoCount > 0
        ? `已转化为笔记，${todoCount} 条待办已转为正文记录`
        : '已转化为笔记',
    )
  }
  catch (err) {
    toast.error(getErrMsg(err, '转化为笔记失败'))
  }
  finally {
    convertingToNote.value = false
  }
}

// 标记整篇事件搞定归档 / 取消归档
async function toggleArchiveEvent() {
  if (!event.value || archivingEvent.value) return
  archivingEvent.value = true
  const targetArchived = !event.value.is_archived
  try {
    const updated = await apiFetch<EventItem>(`/api/v1/events/${event.value.id}`, {
      method: 'PATCH',
      body: {
        is_archived: targetArchived,
        archive_todos: targetArchived,
      },
    })
    await applyEventToForm(updated)
    await refreshBooks()
    toast.success(targetArchived ? '已标记搞定并放入归档' : '已取消归档')
  }
  catch (err) {
    toast.error(getErrMsg(err, '更新归档状态失败'))
  }
  finally {
    archivingEvent.value = false
  }
}

// 删除事件
async function confirmDeleteEvent() {
  if (!event.value) return
  const targetBookId = event.value.book_id
  deletingEvent.value = true
  try {
    const wasNote = event.value.entry_type === 'note'
    await apiFetch(`/api/v1/events/${event.value.id}`, {
      method: 'DELETE',
      query: { delete_todos: deleteLinkedTodos.value },
    })
    showDeleteModal.value = false
    toast.success(wasNote ? '笔记已删除' : '事件已删除')
    await refreshBooks()
    await router.push(wasNote ? '/notes' : `/books/${targetBookId}`)
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除事件失败'))
  }
  finally {
    deletingEvent.value = false
  }
}

// 待办清单
async function addEventTodo() {
  if (!event.value || !newTodoTitle.value.trim()) return
  creatingTodo.value = true
  try {
    const created = await apiFetch<TodoItem>('/api/v1/todos', {
      method: 'POST',
      body: {
        book_id: event.value.book_id,
        event_id: event.value.id,
        title: newTodoTitle.value.trim(),
        priority: newTodoPriority.value,
        due_at: newTodoDueLocal.value ? new Date(newTodoDueLocal.value).toISOString() : null,
        remind_at: newTodoRemindLocal.value ? new Date(newTodoRemindLocal.value).toISOString() : null,
      },
    })
    event.value = {
      ...event.value,
      todos: [...event.value.todos, created],
    }
    newTodoTitle.value = ''
    newTodoDueLocal.value = ''
    newTodoRemindLocal.value = ''
    showNewTodoOptions.value = false
    await refreshBooks()
  }
  catch (err) {
    toast.error(getErrMsg(err, '添加待办失败'))
  }
  finally {
    creatingTodo.value = false
  }
}

async function toggleTodoDone(todo: TodoItem) {
  if (!event.value) return
  const nextStatus: TodoStatus = todo.status === 'done' ? 'pending' : 'done'
  try {
    const updated = await apiFetch<TodoItem>(`/api/v1/todos/${todo.id}`, {
      method: 'PATCH',
      body: { status: nextStatus } as TodoUpdateRequest,
    })
    event.value = {
      ...event.value,
      todos: event.value.todos.map(t => (t.id === updated.id ? updated : t)),
    }
    if (expandedTodoId.value === updated.id) todoEditForm.status = updated.status
    await refreshBooks()
  }
  catch (err) {
    toast.error(getErrMsg(err, '更新待办失败'))
  }
}

function toggleExpandTodo(todo: TodoItem) {
  if (expandedTodoId.value === todo.id) {
    expandedTodoId.value = null
    return
  }
  expandedTodoId.value = todo.id
  todoEditForm.title = todo.title
  todoEditForm.description = todo.description || ''
  todoEditForm.status = todo.status
  todoEditForm.priority = todo.priority
  todoEditForm.dueLocal = toDatetimeLocal(todo.due_at)
  todoEditForm.remindLocal = toDatetimeLocal(todo.remind_at)
}

async function saveTodoEdit(todo: TodoItem) {
  if (!event.value || !todoEditForm.title.trim()) {
    toast.error('待办内容不能为空')
    return
  }
  savingTodoId.value = todo.id
  try {
    const body: TodoUpdateRequest = {
      title: todoEditForm.title.trim(),
      description: todoEditForm.description.trim(),
      status: todoEditForm.status,
      priority: todoEditForm.priority,
      due_at: todoEditForm.dueLocal ? new Date(todoEditForm.dueLocal).toISOString() : null,
      remind_at: todoEditForm.remindLocal ? new Date(todoEditForm.remindLocal).toISOString() : null,
      clear_due_at: !todoEditForm.dueLocal,
      clear_remind_at: !todoEditForm.remindLocal,
    }
    const updated = await apiFetch<TodoItem>(`/api/v1/todos/${todo.id}`, {
      method: 'PATCH',
      body,
    })
    event.value = {
      ...event.value,
      todos: event.value.todos.map(t => (t.id === updated.id ? updated : t)),
    }
    expandedTodoId.value = null
    await refreshBooks()
    toast.success('待办已更新')
  }
  catch (err) {
    toast.error(getErrMsg(err, '保存待办失败'))
  }
  finally {
    savingTodoId.value = null
  }
}

async function deleteTodoItem(todo: TodoItem) {
  if (!event.value) return
  try {
    await apiFetch(`/api/v1/todos/${todo.id}`, { method: 'DELETE' })
    event.value = {
      ...event.value,
      todos: event.value.todos.filter(t => t.id !== todo.id),
    }
    if (expandedTodoId.value === todo.id) expandedTodoId.value = null
    await refreshBooks()
  }
  catch (err) {
    toast.error(getErrMsg(err, '删除待办失败'))
  }
}

function isTodoOverdue(todo: TodoItem): boolean {
  if (!todo.due_at || todo.status === 'done' || todo.status === 'archived') return false
  return new Date(todo.due_at).getTime() < Date.now()
}
</script>

<template>
  <AppShell :active-book-id="event?.book_id || null" :enable-global-paste="false">
    <div v-if="loading && !event" class="state-box">
      <span class="spinner" />
      <span>正在打开笔记...</span>
    </div>

    <div v-else-if="loadError && !event" class="state-box">
      <p class="err-msg">{{ loadError }}</p>
      <NuxtLink to="/" class="btn-secondary">返回工作台</NuxtLink>
    </div>

    <div v-else-if="event" class="note-page" @paste="handleNotePaste">
      <!-- 顶部极简文档栏 -->
      <header class="doc-bar">
        <div class="doc-crumb">
          <NuxtLink
            :to="isNoteEntry ? '/notes' : `/books/${event.book_id}`"
            class="back-btn"
            :title="isNoteEntry ? '返回笔记汇总' : '返回所属事件簿'"
          >
            ←
          </NuxtLink>
          <select
            v-model="form.book_id"
            class="book-inline-select"
            aria-label="所属事件簿"
            @change="handleBookChange"
          >
            <option v-for="b in books" :key="b.id" :value="b.id">
              {{ b.name }}{{ b.is_default ? '（默认）' : '' }}
            </option>
          </select>
        </div>

        <div class="doc-actions">
          <span v-if="isDirty" class="dirty-dot" title="有未保存更改" />
          <template v-if="!isNoteEntry">
            <button
              type="button"
              class="btn-secondary btn-sm"
              :disabled="archivingEvent"
              @click="toggleArchiveEvent"
            >
              {{ event.is_archived ? '取消归档' : '✓ 搞定归档' }}
            </button>
            <button
              type="button"
              class="btn-secondary btn-sm"
              :disabled="convertingToNote"
              @click="convertToNote"
            >
              {{ convertingToNote ? '转化中…' : '转化为笔记' }}
            </button>
          </template>
          <button
            type="button"
            class="btn-text"
            :disabled="event.ai_status === 'processing' || event.ai_status === 'pending'"
            @click="openAnalyzeModal"
          >
            {{ event.ai_status === 'none' ? '✦ AI 分析' : '↻ 重新分析' }}
          </button>
          <button
            type="button"
            :class="isDirty ? 'btn-primary btn-sm' : 'btn-secondary btn-sm'"
            :disabled="savingEvent || !isDirty"
            @click="saveEvent"
          >
            {{ savingEvent ? '保存中…' : (isDirty ? '保存' : '已保存') }}
          </button>
          <button type="button" class="btn-text danger" @click="showDeleteModal = true">
            删除
          </button>
        </div>
      </header>

      <!-- 居中沉浸式笔记正文画布 -->
      <article class="doc-canvas">
        <!-- AI 运行中/失败轻提示 -->
        <div v-if="event.ai_status === 'processing' || event.ai_status === 'pending'" class="doc-notice info">
          <span class="spinner" />
          <span>大模型正在后台分析内容并提炼待办，完成后将自动刷新…</span>
        </div>
        <div v-else-if="event.ai_status === 'failed' && event.ai_error" class="doc-notice error">
          <span>AI 分析失败：{{ event.ai_error }}</span>
          <button type="button" class="btn-text" @click="openAnalyzeModal">重试</button>
        </div>

        <!-- 无边框大标题 -->
        <input
          v-model="form.title"
          type="text"
          maxlength="120"
          class="doc-title-input"
          placeholder="无标题事件"
        >

        <!-- 轻元数据 + 内联标签行 -->
        <div class="doc-meta-line">
          <span class="meta-time">{{ formatDateTime(event.created_at) }}</span>
          <span class="meta-sep">·</span>
          <span v-if="isNoteEntry" class="mode-pill success">笔记</span>
          <span v-else-if="event.is_archived" class="mode-pill success">已搞定归档</span>
          <span class="mode-pill" :class="aiStatusBadge.cls">{{ aiStatusBadge.label }}</span>

          <span v-if="selectedTagObjects.length || newTags.length" class="meta-sep">·</span>

          <span
            v-for="tag in selectedTagObjects"
            :key="tag.id"
            class="doc-tag"
          >
            <span class="tag-dot" :style="{ background: tag.color }" />
            <span>{{ tag.name }}</span>
            <button type="button" class="tag-remove" aria-label="移除标签" @click="toggleTag(tag.id)">×</button>
          </span>

          <span
            v-for="tagName in newTags"
            :key="`new-${tagName}`"
            class="doc-tag is-new"
          >
            <span>{{ tagName }}</span>
            <button type="button" class="tag-remove" aria-label="移除新标签" @click="removeNewTag(tagName)">×</button>
          </span>

          <button type="button" class="doc-tag-add" @click="openTagPicker">
            + 标签
          </button>
        </div>

        <!-- 轻盈标签选择抽屉（点击 + 标签 时才展开） -->
        <div v-if="showTagPicker" class="tag-popover">
          <div class="tag-popover-input-row">
            <input
              ref="tagInputRef"
              v-model="newTagInput"
              type="text"
              maxlength="32"
              class="input"
              placeholder="输入新标签名回车，或直接点选下方已有标签"
              @keydown.enter.prevent="addNewTag"
              @keydown.escape.prevent="showTagPicker = false"
            >
            <button type="button" class="btn-secondary btn-sm" @click="addNewTag">添加</button>
          </div>
          <div v-if="unselectedBookTags.length" class="tag-list">
            <button
              v-for="tag in unselectedBookTags"
              :key="tag.id"
              type="button"
              class="tag-btn"
              @click="toggleTag(tag.id)"
            >
              <span class="tag-dot" :style="{ background: tag.color }" />
              <span># {{ tag.name }}</span>
            </button>
          </div>
        </div>

        <!-- AI 总结与关键信息（列表简洁摘要 + 详情结构化 Markdown） -->
        <section v-if="form.ai_brief || form.ai_summary || editingSummary" class="doc-summary-callout">
          <div class="callout-head">
            <span class="callout-title">✦ AI 总结与关键信息</span>
            <button
              type="button"
              class="btn-text btn-sm"
              @click="editingSummary = !editingSummary"
            >
              {{ editingSummary ? '预览' : '编辑' }}
            </button>
          </div>
          <template v-if="editingSummary">
            <input
              v-model="form.ai_brief"
              type="text"
              maxlength="300"
              class="input callout-brief-input"
              placeholder="一句话简洁总结（展示在事件列表页）"
            >
            <textarea
              v-model="form.ai_summary"
              rows="6"
              maxlength="5000"
              class="callout-textarea"
              placeholder="详细总结与关键信息（支持 Markdown）：&#10;### 关键信息&#10;- **时间**：...&#10;- **地点**：...&#10;- **账号 / 邮箱**：`...`"
            />
          </template>
          <template v-else>
            <p v-if="form.ai_brief" class="callout-brief" @dblclick="editingSummary = true">
              {{ form.ai_brief }}
            </p>
            <MarkdownView
              v-if="form.ai_summary"
              :content="form.ai_summary"
              class="callout-md"
              @dblclick="editingSummary = true"
            />
          </template>
        </section>

        <!-- 沉浸式笔记正文（支持 Markdown 书写与实时预览） -->
        <section class="doc-body-section">
          <div class="note-body-head">
            <span class="note-body-label">笔记正文 · Markdown</span>
            <button
              v-if="form.note.trim()"
              type="button"
              class="btn-text btn-sm"
              @click="editingNote ? (editingNote = false) : startEditingNote()"
            >
              {{ editingNote ? '预览' : '编辑' }}
            </button>
          </div>
          <textarea
            v-if="editingNote || !form.note.trim()"
            ref="noteTextareaRef"
            v-model="form.note"
            maxlength="5000"
            class="doc-note-editor"
            placeholder="在这里书写 Markdown 笔记、会议纪要或补充关键信息（支持 ### 标题、**加粗**、- 列表、`账号/邮箱`、表格）……&#10;直接 ⌘V 粘贴图片或音频可附加到下方"
            @input="autoResizeNote"
          />
          <div
            v-else
            class="doc-note-preview"
            title="双击编辑 Markdown 原文"
            @dblclick="startEditingNote"
          >
            <MarkdownView :content="form.note" />
          </div>
        </section>

        <!-- 待办清单主角区（仅「事件」展示；转化为笔记后待办已融入正文记录） -->
        <section v-if="!isNoteEntry" class="doc-section">
          <div class="section-head">
            <h2 class="section-title">待办清单</h2>
            <span v-if="event.todos.length" class="section-count mono">
              {{ doneTodoCount }} / {{ event.todos.length }}
            </span>
          </div>

          <div class="todo-stack">
            <div
              v-for="todo in event.todos"
              :key="todo.id"
              class="note-todo"
              :class="{ done: todo.status === 'done', expanded: expandedTodoId === todo.id }"
            >
              <div class="note-todo-row">
                <button
                  type="button"
                  class="chk"
                  :aria-label="todo.status === 'done' ? '标为未完成' : '标为已完成'"
                  @click="toggleTodoDone(todo)"
                >
                  {{ todo.status === 'done' ? '✓' : '' }}
                </button>
                <div class="note-todo-main" @click="toggleExpandTodo(todo)">
                  <span class="note-todo-title">{{ todo.title }}</span>
                  <span v-if="todo.description && expandedTodoId !== todo.id" class="note-todo-desc">
                    {{ todo.description }}
                  </span>
                </div>
                <div class="note-todo-meta" @click="toggleExpandTodo(todo)">
                  <span v-if="todo.priority === 'high'" class="prio-dot high" title="高优先级" />
                  <span v-else-if="todo.priority === 'low'" class="prio-dot low" title="低优先级" />
                  <span v-if="todo.due_at" class="todo-due" :class="{ urgent: isTodoOverdue(todo) }">
                    {{ formatDateTime(todo.due_at) }}
                  </span>
                </div>
              </div>

              <!-- 轻展开待办细节编辑 -->
              <div v-if="expandedTodoId === todo.id" class="note-todo-editor">
                <input
                  v-model="todoEditForm.title"
                  type="text"
                  maxlength="255"
                  class="input"
                  placeholder="待办内容"
                >
                <textarea
                  v-model="todoEditForm.description"
                  rows="2"
                  maxlength="3000"
                  class="textarea"
                  placeholder="补充说明（可选）"
                />
                <div class="todo-edit-grid">
                  <select v-model="todoEditForm.priority" class="select">
                    <option value="high">高优先级</option>
                    <option value="medium">中优先级</option>
                    <option value="low">低优先级</option>
                  </select>
                  <input v-model="todoEditForm.dueLocal" type="datetime-local" class="input" title="截止时间">
                  <input v-model="todoEditForm.remindLocal" type="datetime-local" class="input" title="提醒时间">
                </div>
                <div class="todo-edit-actions">
                  <button type="button" class="btn-text danger" @click="deleteTodoItem(todo)">删除</button>
                  <div class="todo-edit-right">
                    <button type="button" class="btn-text" @click="expandedTodoId = null">取消</button>
                    <button
                      type="button"
                      class="btn-primary btn-sm"
                      :disabled="savingTodoId === todo.id"
                      @click="saveTodoEdit(todo)"
                    >
                      {{ savingTodoId === todo.id ? '保存中…' : '保存待办' }}
                    </button>
                  </div>
                </div>
              </div>
            </div>

            <!-- 底部极简行内新建待办 -->
            <form class="add-todo-line" @submit.prevent="addEventTodo">
              <span class="add-todo-plus">+</span>
              <input
                v-model="newTodoTitle"
                type="text"
                maxlength="255"
                class="add-todo-input"
                placeholder="添加一条待办，回车创建…"
              >
              <button
                type="button"
                class="btn-text btn-sm"
                @click="showNewTodoOptions = !showNewTodoOptions"
              >
                {{ showNewTodoOptions ? '收起' : '时间 / 优先级' }}
              </button>
              <button
                v-if="newTodoTitle.trim()"
                type="submit"
                class="btn-primary btn-sm"
                :disabled="creatingTodo"
              >
                添加
              </button>
            </form>

            <div v-if="showNewTodoOptions" class="new-todo-extras">
              <select v-model="newTodoPriority" class="select">
                <option value="high">高优先级</option>
                <option value="medium">中优先级</option>
                <option value="low">低优先级</option>
              </select>
              <input v-model="newTodoDueLocal" type="datetime-local" class="input" title="截止时间">
              <input v-model="newTodoRemindLocal" type="datetime-local" class="input" title="提醒时间">
            </div>
          </div>
        </section>

        <!-- 附件区：照片画廊 + 音频播放器 -->
        <section class="doc-section attachments-section">
          <div class="section-head">
            <h2 class="section-title">
              附件
              <span class="section-sub">
                {{ event.images.length }} 张图片<template v-if="event.audios?.length"> · {{ event.audios.length }} 段音频</template>
              </span>
            </h2>
            <button
              type="button"
              class="btn-text"
              :disabled="uploadingImages || event.images.length >= maxImagesPerEvent"
              @click="triggerUploadImages"
            >
              {{ uploadingImages ? '上传中…' : '+ 添加图片' }}
            </button>
            <input
              ref="fileInputRef"
              type="file"
              accept="image/*"
              multiple
              class="sr-only"
              @change="onAppendImagesChange"
            >
          </div>

          <!-- 干净的照片墙网格 -->
          <div v-if="event.images.length" class="photo-gallery">
            <div
              v-for="(img, idx) in event.images"
              :key="img.id"
              class="gallery-tile"
            >
              <button
                type="button"
                class="gallery-img-btn"
                title="点击查看大图"
                @click="openImageAt(idx)"
              >
                <img
                  :src="resolveAssetUrl(img.thumb_url || img.original_url)"
                  :alt="img.original_filename || `图片 ${idx + 1}`"
                  loading="lazy"
                >
              </button>
              <div class="gallery-hover-bar">
                <div class="hover-left">
                  <button
                    v-if="idx > 0"
                    type="button"
                    class="hover-icon-btn"
                    title="左移"
                    :disabled="reorderingImages"
                    @click.stop="moveImage(idx, -1)"
                  >
                    ←
                  </button>
                  <button
                    v-if="idx < event.images.length - 1"
                    type="button"
                    class="hover-icon-btn"
                    title="右移"
                    :disabled="reorderingImages"
                    @click.stop="moveImage(idx, 1)"
                  >
                    →
                  </button>
                </div>
                <div class="hover-right">
                  <a
                    :href="resolveAssetUrl(img.original_url)"
                    :download="img.original_filename || 'image'"
                    target="_blank"
                    rel="noopener noreferrer"
                    class="hover-icon-btn"
                    title="下载原图"
                    @click.stop
                  >
                    ↓
                  </a>
                  <button
                    type="button"
                    class="hover-icon-btn danger"
                    title="删除图片"
                    :disabled="deletingImageId === img.id"
                    @click.stop="deleteImage(img.id)"
                  >
                    ×
                  </button>
                </div>
              </div>
            </div>

            <button
              v-if="event.images.length < maxImagesPerEvent"
              type="button"
              class="gallery-add-tile"
              :disabled="uploadingImages"
              @click="triggerUploadImages"
            >
              <span>+</span>
              <span>添加图片</span>
            </button>
          </div>

          <!-- 音频附件播放与管理 -->
          <div class="audio-block">
            <EventAudioList
              :audios="event.audios || []"
              :editable="true"
              :uploading="uploadingAudios"
              :deleting-id="deletingAudioId"
              @upload="onAppendAudios"
              @delete="onDeleteAudio"
            />
          </div>
        </section>
      </article>
    </div>

    <!-- 高清原图灯箱 -->
    <ImageLightbox
      v-model:open="lightboxOpen"
      :images="event?.images || []"
      :initial-index="lightboxIndex"
    />

    <!-- 重新 AI 分析弹窗 -->
    <Teleport to="body">
      <div v-if="showAnalyzeModal" class="modal-backdrop" @click.self="showAnalyzeModal = false">
        <div class="modal-card modal-sm">
          <div class="modal-header">
            <h3 class="modal-title">{{ event?.ai_status === 'none' ? '用大模型分析' : '重新 AI 分析' }}</h3>
            <button type="button" class="btn-text" @click="showAnalyzeModal = false">关闭</button>
          </div>
          <div class="modal-body">
            <div class="field">
              <label class="field-label" for="analyzeProviderSelect">选用大模型</label>
              <select id="analyzeProviderSelect" v-model="analyzeProviderId" class="select">
                <option value="">使用系统默认模型</option>
                <option v-for="opt in llmOptions" :key="opt.id" :value="opt.id">
                  {{ opt.name }}（{{ opt.model_name }}）
                </option>
              </select>
            </div>
            <div class="field">
              <label class="field-label">待办更新方式</label>
              <div class="radio-stack">
                <label class="radio-card" :class="{ active: analyzeStrategy === 'replace_uncompleted' }">
                  <input v-model="analyzeStrategy" type="radio" value="replace_uncompleted">
                  <div>
                    <div class="radio-title">替换未完成的 AI 待办（推荐）</div>
                    <div class="radio-desc">保留已完成及手工新建待办，仅更新未完成的 AI 提取项。</div>
                  </div>
                </label>
                <label class="radio-card" :class="{ active: analyzeStrategy === 'append' }">
                  <input v-model="analyzeStrategy" type="radio" value="append">
                  <div>
                    <div class="radio-title">追加新待办</div>
                    <div class="radio-desc">保留全部现有待办，将本次新提取的待办追加到列表末尾。</div>
                  </div>
                </label>
              </div>
            </div>
          </div>
          <div class="modal-footer">
            <button type="button" class="btn-secondary" @click="showAnalyzeModal = false">取消</button>
            <button type="button" class="btn-primary" :disabled="analyzing" @click="submitAnalyze">
              {{ analyzing ? '提交中…' : '开始分析' }}
            </button>
          </div>
        </div>
      </div>
    </Teleport>

    <!-- 删除事件确认弹窗 -->
    <Teleport to="body">
      <div v-if="showDeleteModal" class="modal-backdrop" @click.self="showDeleteModal = false">
        <div class="modal-card modal-sm">
          <div class="modal-header">
            <h3 class="modal-title">删除这篇事件笔记</h3>
            <button type="button" class="btn-text" @click="showDeleteModal = false">关闭</button>
          </div>
          <div class="modal-body">
            <p class="delete-warn">删除后，该事件关联的原始图片与音频将一并从存储清理且不可恢复。</p>
            <label class="checkbox-line">
              <input v-model="deleteLinkedTodos" type="checkbox">
              <span>同时删除关联的 {{ event?.todos.length || 0 }} 条待办事项</span>
            </label>
          </div>
          <div class="modal-footer">
            <button type="button" class="btn-secondary" @click="showDeleteModal = false">取消</button>
            <button type="button" class="btn-danger" :disabled="deletingEvent" @click="confirmDeleteEvent">
              {{ deletingEvent ? '删除中…' : '确认删除' }}
            </button>
          </div>
        </div>
      </div>
    </Teleport>
  </AppShell>
</template>

<style scoped>
.state-box {
  min-height: 55vh;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: var(--ink-3);
}

.err-msg {
  color: var(--red);
}

.note-page {
  display: flex;
  flex-direction: column;
  min-height: calc(100vh - 56px);
}

/* 顶部极简文档栏 */
.doc-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 14px;
  margin-bottom: 10px;
  border-bottom: 1px solid var(--line);
}

.doc-crumb {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.back-btn {
  width: 28px;
  height: 28px;
  border-radius: 7px;
  display: grid;
  place-items: center;
  color: var(--ink-2);
  font-size: 15px;
  transition: background 0.14s ease, color 0.14s ease;
}

.back-btn:hover {
  background: var(--bg-hover);
  color: var(--ink-1);
}

.book-inline-select {
  border: none;
  background: transparent;
  color: var(--ink-2);
  font-size: 13px;
  font-weight: 500;
  padding: 4px 8px;
  border-radius: 7px;
  cursor: pointer;
  outline: none;
  font-family: var(--sans);
}

.book-inline-select:hover,
.book-inline-select:focus {
  background: var(--bg-hover);
  color: var(--ink-1);
}

.doc-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.dirty-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--accent-blue);
}

/* 居中沉浸式笔记画布 */
.doc-canvas {
  width: 100%;
  max-width: 760px;
  margin: 14px auto 48px;
  display: flex;
  flex-direction: column;
  gap: 18px;
}

.doc-notice {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 14px;
  border-radius: 10px;
  font-size: 12.5px;
}

.doc-notice.info {
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
  justify-content: flex-start;
}

.doc-notice.error {
  background: var(--red-soft);
  color: var(--red);
}

/* 无边框大标题 */
.doc-title-input {
  width: 100%;
  border: none;
  background: transparent;
  color: var(--ink-1);
  font-size: 27px;
  font-weight: 700;
  letter-spacing: -0.025em;
  line-height: 1.3;
  outline: none;
  font-family: var(--sans);
  padding: 2px 0;
}

.doc-title-input::placeholder {
  color: var(--ink-3);
  opacity: 0.65;
}

/* 轻元数据与标签行 */
.doc-meta-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  font-size: 12px;
  color: var(--ink-3);
  margin-top: -6px;
}

.meta-sep {
  opacity: 0.5;
}

.doc-tag {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--bg-subtle);
  color: var(--ink-2);
  font-size: 11.5px;
}

.doc-tag.is-new {
  background: var(--accent-blue-soft);
  color: var(--accent-blue);
}

.tag-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
}

.tag-remove {
  border: none;
  background: transparent;
  color: var(--ink-3);
  cursor: pointer;
  font-size: 13px;
  line-height: 1;
  padding: 0 1px;
  opacity: 0.6;
}

.doc-tag:hover .tag-remove {
  opacity: 1;
  color: var(--red);
}

.doc-tag-add {
  border: none;
  background: transparent;
  color: var(--ink-3);
  font-size: 11.5px;
  cursor: pointer;
  padding: 2px 6px;
  border-radius: 6px;
  font-family: var(--sans);
}

.doc-tag-add:hover {
  background: var(--bg-hover);
  color: var(--ink-1);
}

.tag-popover {
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.tag-popover-input-row {
  display: flex;
  gap: 8px;
}

/* AI 总结阅读摘录卡片 */
.doc-summary-callout {
  padding: 13px 16px;
  border-radius: 10px;
  background: var(--bg-subtle);
  border-left: 3px solid var(--accent-blue);
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.callout-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.callout-title {
  font-size: 12px;
  font-weight: 600;
  color: var(--accent-blue);
}

.callout-brief {
  font-size: 13.5px;
  font-weight: 500;
  color: var(--ink-1);
  line-height: 1.6;
  padding-bottom: 8px;
  border-bottom: 1px dashed var(--line);
  cursor: text;
}

.callout-brief:last-child {
  padding-bottom: 0;
  border-bottom: none;
}

.callout-brief-input {
  background: var(--bg-surface);
  font-size: 13px;
}

.callout-md {
  cursor: text;
}

.callout-textarea {
  width: 100%;
  border: 1px solid var(--line-strong);
  border-radius: 8px;
  background: var(--bg-surface);
  color: var(--ink-1);
  padding: 10px 12px;
  font-size: 13px;
  line-height: 1.7;
  font-family: var(--mono);
  resize: vertical;
  outline: none;
}

/* 沉浸式笔记正文 */
.doc-body-section {
  padding: 4px 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.note-body-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.note-body-label {
  font-size: 11.5px;
  font-weight: 500;
  color: var(--ink-3);
}

.doc-note-preview {
  padding: 4px 0 6px;
  cursor: text;
}

.doc-note-editor {
  width: 100%;
  min-height: 110px;
  border: none;
  background: transparent;
  color: var(--ink-1);
  font-size: 14.5px;
  line-height: 1.85;
  font-family: var(--sans);
  resize: none;
  outline: none;
  overflow: hidden;
  display: block;
}

.doc-note-editor::placeholder {
  color: var(--ink-3);
  opacity: 0.7;
}

/* 笔记分区 */
.doc-section {
  padding-top: 20px;
  border-top: 1px solid var(--line);
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--ink-1);
  display: flex;
  align-items: center;
  gap: 8px;
}

.section-sub {
  font-size: 12px;
  font-weight: 400;
  color: var(--ink-3);
}

.section-count {
  font-size: 12px;
  color: var(--ink-3);
}

/* 待办清单 */
.todo-stack {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.note-todo {
  border-radius: 9px;
  transition: background 0.12s ease;
}

.note-todo:hover {
  background: var(--bg-subtle);
}

.note-todo.expanded {
  background: var(--bg-subtle);
  padding-bottom: 10px;
}

.note-todo-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 8px 10px;
}

.note-todo-row .chk {
  margin-top: 2px;
}

.note-todo-main {
  flex: 1;
  min-width: 0;
  cursor: pointer;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.note-todo-title {
  font-size: 14px;
  color: var(--ink-1);
  line-height: 1.5;
}

.note-todo.done .note-todo-title {
  color: var(--ink-3);
  text-decoration: line-through;
}

.note-todo-desc {
  font-size: 12px;
  color: var(--ink-3);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.note-todo-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
  cursor: pointer;
  padding-top: 2px;
}

.prio-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.prio-dot.high {
  background: var(--red);
}

.prio-dot.low {
  background: var(--ink-3);
  opacity: 0.55;
}

.note-todo-editor {
  padding: 4px 10px 4px 36px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.todo-edit-grid {
  display: grid;
  grid-template-columns: 120px 1fr 1fr;
  gap: 8px;
}

.todo-edit-actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.todo-edit-right {
  display: flex;
  align-items: center;
  gap: 6px;
}

/* 行内添加待办 */
.add-todo-line {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 7px 10px;
  border-radius: 9px;
  transition: background 0.12s ease;
}

.add-todo-line:focus-within {
  background: var(--bg-subtle);
}

.add-todo-plus {
  width: 16px;
  text-align: center;
  font-size: 16px;
  color: var(--ink-3);
  flex-shrink: 0;
}

.add-todo-input {
  flex: 1;
  border: none;
  background: transparent;
  color: var(--ink-1);
  font-size: 13.5px;
  outline: none;
  font-family: var(--sans);
}

.add-todo-input::placeholder {
  color: var(--ink-3);
}

.new-todo-extras {
  padding: 6px 10px 6px 35px;
  display: grid;
  grid-template-columns: 120px 1fr 1fr;
  gap: 8px;
}

/* 照片墙附件 */
.photo-gallery {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(156px, 1fr));
  gap: 10px;
}

.gallery-tile {
  position: relative;
  aspect-ratio: 4 / 3;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--line);
  background: var(--bg-subtle);
}

.gallery-img-btn {
  width: 100%;
  height: 100%;
  border: none;
  padding: 0;
  background: transparent;
  cursor: zoom-in;
  display: block;
}

.gallery-img-btn img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
  transition: transform 0.2s ease;
}

.gallery-tile:hover .gallery-img-btn img {
  transform: scale(1.03);
}

.gallery-hover-bar {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  padding: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  background: linear-gradient(transparent, rgba(0, 0, 0, 0.58));
  opacity: 0;
  transition: opacity 0.15s ease;
}

.gallery-tile:hover .gallery-hover-bar {
  opacity: 1;
}

.hover-left,
.hover-right {
  display: flex;
  align-items: center;
  gap: 4px;
}

.hover-icon-btn {
  width: 24px;
  height: 24px;
  border-radius: 6px;
  border: none;
  background: rgba(15, 23, 42, 0.72);
  color: #ffffff;
  font-size: 12px;
  cursor: pointer;
  display: grid;
  place-items: center;
  text-decoration: none;
}

.hover-icon-btn:hover {
  background: rgba(15, 23, 42, 0.92);
}

.hover-icon-btn.danger:hover {
  background: var(--red);
}

.gallery-add-tile {
  aspect-ratio: 4 / 3;
  border-radius: 10px;
  border: 1px dashed var(--line-strong);
  background: transparent;
  color: var(--ink-3);
  cursor: pointer;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  font-size: 12px;
  font-family: var(--sans);
  transition: all 0.14s ease;
}

.gallery-add-tile:hover {
  border-color: var(--accent-blue);
  color: var(--accent-blue);
  background: var(--accent-blue-soft);
}

.audio-block {
  margin-top: 4px;
}

/* 弹窗小样式 */
.modal-sm {
  max-width: 460px;
}

.radio-stack {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.radio-card {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px solid var(--line);
  cursor: pointer;
}

.radio-card.active {
  border-color: var(--accent-blue);
  background: var(--accent-blue-soft);
}

.radio-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--ink-1);
}

.radio-desc {
  font-size: 12px;
  color: var(--ink-3);
  margin-top: 2px;
}

.delete-warn {
  font-size: 13px;
  color: var(--ink-2);
  line-height: 1.6;
}

.checkbox-line {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--ink-1);
  cursor: pointer;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
}

@media (max-width: 720px) {
  .doc-bar {
    flex-direction: column;
    align-items: stretch;
    gap: 10px;
    padding-bottom: 12px;
  }

  .doc-crumb {
    justify-content: flex-start;
  }

  .doc-actions {
    width: 100%;
    justify-content: space-between;
    flex-wrap: wrap;
    gap: 6px;
  }

  .doc-canvas {
    margin: 10px auto 24px;
    gap: 14px;
  }

  .doc-title-input {
    font-size: 21px;
  }

  .doc-summary-callout {
    padding: 12px 13px;
  }

  .note-todo-row {
    padding: 10px 6px;
  }

  .add-todo-line {
    flex-wrap: wrap;
  }

  .todo-edit-grid,
  .new-todo-extras {
    grid-template-columns: 1fr;
  }

  .photo-gallery {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 8px;
  }

  .gallery-hover-bar {
    opacity: 1;
  }
}
</style>
