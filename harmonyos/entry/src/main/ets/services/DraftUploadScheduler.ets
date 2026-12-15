import { FlyTodoRdbStore } from '../database/FlyTodoRdbStore'
import { SandboxFileManager } from '../media/SandboxFileManager'
import { EventItem } from '../model/ApiModels'
import { DraftEvent, DraftStatus } from '../model/LocalModels'
import { ApiError, FlyTodoApiClient } from '../network/FlyTodoApiClient'
import { Logger } from '../utils/Logger'

export interface DraftUploadCallbacks {
  onDraftsChanged: () => void
  onEventUploaded: (event: EventItem) => void
}

export class DraftUploadScheduler {
  private static instance: DraftUploadScheduler | undefined = undefined
  private isProcessing: boolean = false
  private callbacks: DraftUploadCallbacks | undefined = undefined
  private retryTimer: number = -1

  static getInstance(): DraftUploadScheduler {
    if (!DraftUploadScheduler.instance) {
      DraftUploadScheduler.instance = new DraftUploadScheduler()
    }
    return DraftUploadScheduler.instance
  }

  setCallbacks(callbacks: DraftUploadCallbacks): void {
    this.callbacks = callbacks
  }

  async enqueueDraft(draft: DraftEvent, immediateUpload: boolean): Promise<void> {
    const rdb = FlyTodoRdbStore.getInstance()
    draft.status = immediateUpload ? DraftStatus.QUEUED : DraftStatus.LOCAL_DRAFT
    draft.updatedAt = Date.now()
    await rdb.saveDraft(draft)
    this.callbacks?.onDraftsChanged()
    if (immediateUpload) {
      void this.processQueue(draft.profileId)
    }
  }

  async retryDraft(draftId: string, profileId: string): Promise<void> {
    const rdb = FlyTodoRdbStore.getInstance()
    await rdb.updateDraftStatus(draftId, DraftStatus.QUEUED, 0, '')
    this.callbacks?.onDraftsChanged()
    void this.processQueue(profileId)
  }

  async retryAll(profileId: string): Promise<void> {
    const rdb = FlyTodoRdbStore.getInstance()
    const list = await rdb.loadDrafts(profileId)
    for (let i = 0; i < list.length; i++) {
      if (list[i].status === DraftStatus.FAILED_RETRYABLE || list[i].status === DraftStatus.FAILED_FATAL) {
        await rdb.updateDraftStatus(list[i].draftId, DraftStatus.QUEUED, 0, '')
      }
    }
    this.callbacks?.onDraftsChanged()
    void this.processQueue(profileId)
  }

  async deleteDraftAndFiles(draftId: string): Promise<void> {
    await FlyTodoRdbStore.getInstance().deleteDraft(draftId)
    SandboxFileManager.cleanupDraftDir(draftId)
    this.callbacks?.onDraftsChanged()
  }

  async processQueue(profileId: string): Promise<void> {
    if (!profileId || this.isProcessing) {
      return
    }
    const api = FlyTodoApiClient.getInstance()
    if (!api.getBaseUrl() || !api.getToken()) {
      return
    }

    this.isProcessing = true
    let hasRetryableFailure = false
    try {
      const rdb = FlyTodoRdbStore.getInstance()
      const pending = await rdb.loadPendingUploadDrafts(profileId)
      for (let i = 0; i < pending.length; i++) {
        const draft = pending[i]
        await rdb.updateDraftStatus(draft.draftId, DraftStatus.UPLOADING, draft.retryCount, '')
        this.callbacks?.onDraftsChanged()

        try {
          const created = await api.createEventFromDraft(draft)
          await rdb.deleteDraft(draft.draftId)
          SandboxFileManager.cleanupDraftDir(draft.draftId)
          this.callbacks?.onDraftsChanged()
          this.callbacks?.onEventUploaded(created)
          Logger.info('DraftScheduler', `Uploaded draft=${draft.draftId} -> event=${created.id}`)
        } catch (err) {
          const apiErr = err instanceof ApiError ? err : new ApiError('上传异常', 0, true)
          const nextRetry = draft.retryCount + 1
          const isFatal = !apiErr.isNetworkError &&
            (apiErr.statusCode === 400 || apiErr.statusCode === 403 || apiErr.statusCode === 413)
          const nextStatus = isFatal ? DraftStatus.FAILED_FATAL : DraftStatus.FAILED_RETRYABLE
          await rdb.updateDraftStatus(draft.draftId, nextStatus, nextRetry, apiErr.message)
          this.callbacks?.onDraftsChanged()
          if (!isFatal) {
            hasRetryableFailure = true
          }
          Logger.warn('DraftScheduler', `Draft=${draft.draftId} failed (${nextStatus}): ${apiErr.message}`)
        }
      }
    } finally {
      this.isProcessing = false
    }

    if (hasRetryableFailure) {
      this.scheduleBackoffRetry(profileId)
    }
  }

  private scheduleBackoffRetry(profileId: string): void {
    if (this.retryTimer >= 0) {
      return
    }
    this.retryTimer = setTimeout((): void => {
      this.retryTimer = -1
      void this.processQueue(profileId)
    }, 30000)
  }
}
