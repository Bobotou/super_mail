import type { FolderMode } from './types';

export type BootstrapRequestIdentity = { requestId: number; signal: AbortSignal };
export type SessionRequestIdentity = { userId: string; sessionGeneration: number };
export type SessionRequestContext = SessionRequestIdentity & { signal: AbortSignal };
export type WorkspaceRequestIdentity = SessionRequestIdentity & { requestId: number; signal: AbortSignal };
export type MessageListRequestIdentity = SessionRequestIdentity & {
  accountId: string;
  folder: FolderMode;
  requestId: number;
  signal: AbortSignal;
};
export type MessageDetailRequestIdentity = SessionRequestIdentity & {
  messageId: string;
  requestId: number;
  signal: AbortSignal;
};

export class SessionRequestState {
  private sessionGeneration = 0;
  private sessionIdentity: SessionRequestIdentity | null = null;
  private sessionController = new AbortController();
  private bootstrapSequence = 0;
  private workspaceSequence = 0;
  private messageListSequence = 0;
  private messageDetailSequence = 0;
  private bootstrapController: AbortController | null = null;
  private workspaceController: AbortController | null = null;
  private messageListController: AbortController | null = null;
  private messageDetailController: AbortController | null = null;
  private bootstrapRequest: BootstrapRequestIdentity | null = null;
  private workspaceRequest: WorkspaceRequestIdentity | null = null;
  private messageListRequest: MessageListRequestIdentity | null = null;
  private messageDetailRequest: MessageDetailRequestIdentity | null = null;

  beginBootstrap(): BootstrapRequestIdentity {
    this.cancelBootstrap();
    this.bootstrapController = new AbortController();
    const request = { requestId: ++this.bootstrapSequence, signal: this.bootstrapController.signal };
    this.bootstrapRequest = request;
    return request;
  }

  cancelBootstrap(request?: BootstrapRequestIdentity): void {
    if (!this.bootstrapRequest || (request && request.requestId !== this.bootstrapRequest.requestId)) return;
    this.bootstrapController?.abort();
    this.bootstrapController = null;
    this.bootstrapRequest = null;
  }

  isCurrentBootstrap(request: BootstrapRequestIdentity): boolean {
    return this.bootstrapRequest?.requestId === request.requestId;
  }

  adoptSession(userId: string): SessionRequestContext {
    if (!this.sessionIdentity || this.sessionIdentity.userId !== userId) {
      this.abortAuthenticatedRequests();
      this.resetAuthenticatedSequences();
      this.sessionGeneration += 1;
      this.sessionController = new AbortController();
      this.sessionIdentity = { userId, sessionGeneration: this.sessionGeneration };
    }
    return { ...this.sessionIdentity, signal: this.sessionController.signal };
  }

  currentSession(): SessionRequestContext | null {
    return this.sessionIdentity ? { ...this.sessionIdentity, signal: this.sessionController.signal } : null;
  }

  invalidateSession(): void {
    this.cancelBootstrap();
    this.abortAuthenticatedRequests();
    this.sessionGeneration += 1;
    this.sessionIdentity = null;
    this.sessionController = new AbortController();
  }

  isCurrentSession(request: SessionRequestIdentity): boolean {
    return this.matchesSession(request);
  }

  beginWorkspace(): WorkspaceRequestIdentity {
    const session = this.requireSession();
    this.abortWorkspace();
    this.workspaceController = new AbortController();
    const request = { ...session, requestId: ++this.workspaceSequence, signal: this.workspaceController.signal };
    this.workspaceRequest = request;
    return request;
  }

  isCurrentWorkspace(request: WorkspaceRequestIdentity): boolean {
    return this.matchesSession(request) && this.workspaceRequest?.requestId === request.requestId;
  }

  beginMessageList(accountId: string, folder: FolderMode): MessageListRequestIdentity {
    const session = this.requireSession();
    this.cancelMessageList();
    this.messageListController = new AbortController();
    const request = { ...session, accountId, folder, requestId: ++this.messageListSequence, signal: this.messageListController.signal };
    this.messageListRequest = request;
    return request;
  }

  cancelMessageList(): void {
    if (!this.messageListRequest) return;
    this.messageListController?.abort();
    this.messageListController = null;
    this.messageListRequest = null;
  }

  isCurrentMessageList(request: MessageListRequestIdentity): boolean {
    const current = this.messageListRequest;
    return this.matchesSession(request)
      && current?.requestId === request.requestId
      && current.accountId === request.accountId
      && current.folder === request.folder;
  }

  beginMessageDetail(messageId: string): MessageDetailRequestIdentity {
    const session = this.requireSession();
    this.cancelMessageDetail();
    this.messageDetailController = new AbortController();
    const request = { ...session, messageId, requestId: ++this.messageDetailSequence, signal: this.messageDetailController.signal };
    this.messageDetailRequest = request;
    return request;
  }

  cancelMessageDetail(): void {
    if (!this.messageDetailRequest) return;
    this.messageDetailController?.abort();
    this.messageDetailController = null;
    this.messageDetailRequest = null;
  }

  isCurrentMessageDetail(request: MessageDetailRequestIdentity): boolean {
    const current = this.messageDetailRequest;
    return this.matchesSession(request)
      && current?.requestId === request.requestId
      && current.messageId === request.messageId;
  }

  private requireSession(): SessionRequestIdentity {
    if (!this.sessionIdentity) throw new Error('Cannot begin an authenticated request without a session identity.');
    return this.sessionIdentity;
  }

  private matchesSession(request: SessionRequestIdentity): boolean {
    return this.sessionIdentity?.userId === request.userId
      && this.sessionIdentity.sessionGeneration === request.sessionGeneration;
  }

  private resetAuthenticatedSequences(): void {
    this.workspaceSequence = 0;
    this.messageListSequence = 0;
    this.messageDetailSequence = 0;
  }

  private abortAuthenticatedRequests(): void {
    this.sessionController.abort();
    this.abortWorkspace();
    this.cancelMessageList();
    this.cancelMessageDetail();
  }

  private abortWorkspace(): void {
    if (!this.workspaceRequest) return;
    this.workspaceController?.abort();
    this.workspaceController = null;
    this.workspaceRequest = null;
  }
}
