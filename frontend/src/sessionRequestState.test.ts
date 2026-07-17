import { describe, expect, it } from 'vitest';
import { SessionRequestState } from './sessionRequestState';

describe('SessionRequestState', () => {
  it('invalidates the previous identity and aborts all authenticated request signals on logout', () => {
    const requests = new SessionRequestState();
    const sessionA = requests.adoptSession('user-a');
    const workspaceA = requests.beginWorkspace();
    const listA = requests.beginMessageList('account-a', 'INBOX');
    const detailA = requests.beginMessageDetail('message-a');

    expect(sessionA.sessionGeneration).toBeGreaterThan(0);
    expect(requests.isCurrentWorkspace(workspaceA)).toBe(true);
    expect(requests.isCurrentMessageList(listA)).toBe(true);
    expect(requests.isCurrentMessageDetail(detailA)).toBe(true);

    requests.invalidateSession();

    expect(sessionA.signal.aborted).toBe(true);
    expect(workspaceA.signal.aborted).toBe(true);
    expect(listA.signal.aborted).toBe(true);
    expect(detailA.signal.aborted).toBe(true);
    expect(requests.isCurrentWorkspace(workspaceA)).toBe(false);
    expect(requests.isCurrentMessageList(listA)).toBe(false);
    expect(requests.isCurrentMessageDetail(detailA)).toBe(false);

    const sessionB = requests.adoptSession('user-b');
    expect(sessionB.sessionGeneration).toBeGreaterThan(sessionA.sessionGeneration);
    expect(requests.isCurrentSession(sessionA)).toBe(false);
    expect(requests.isCurrentSession(sessionB)).toBe(true);
  });

  it('uses account, folder, message, and request ids to reject superseded same-session responses', () => {
    const requests = new SessionRequestState();
    requests.adoptSession('user-a');

    const inboxA = requests.beginMessageList('account-a', 'INBOX');
    const sentA = requests.beginMessageList('account-a', 'SENT');
    expect(inboxA.requestId).not.toBe(sentA.requestId);
    expect(inboxA.signal.aborted).toBe(true);
    expect(requests.isCurrentMessageList(inboxA)).toBe(false);
    expect(requests.isCurrentMessageList(sentA)).toBe(true);

    const accountB = requests.beginMessageList('account-b', 'SENT');
    expect(requests.isCurrentMessageList(sentA)).toBe(false);
    expect(requests.isCurrentMessageList(accountB)).toBe(true);

    const detailA1 = requests.beginMessageDetail('message-a');
    const detailA2 = requests.beginMessageDetail('message-a');
    const detailB = requests.beginMessageDetail('message-b');
    expect(detailA1.requestId).not.toBe(detailA2.requestId);
    expect(detailA2.signal.aborted).toBe(true);
    expect(requests.isCurrentMessageDetail(detailA1)).toBe(false);
    expect(requests.isCurrentMessageDetail(detailA2)).toBe(false);
    expect(requests.isCurrentMessageDetail(detailB)).toBe(true);
  });

  it('guards StrictMode bootstrap duplicates even when the aborted fetch resolves', () => {
    const requests = new SessionRequestState();
    const first = requests.beginBootstrap();
    const second = requests.beginBootstrap();

    expect(first.requestId).not.toBe(second.requestId);
    expect(first.signal.aborted).toBe(true);
    expect(requests.isCurrentBootstrap(first)).toBe(false);
    expect(requests.isCurrentBootstrap(second)).toBe(true);
  });

  it('restarts authenticated request ids per generation so generation remains independently significant', () => {
    const requests = new SessionRequestState();
    const firstSession = requests.adoptSession('same-user');
    const firstWorkspace = requests.beginWorkspace();
    const firstList = requests.beginMessageList('same-account', 'INBOX');
    const firstDetail = requests.beginMessageDetail('same-message');

    requests.invalidateSession();
    const secondSession = requests.adoptSession('same-user');
    const secondWorkspace = requests.beginWorkspace();
    const secondList = requests.beginMessageList('same-account', 'INBOX');
    const secondDetail = requests.beginMessageDetail('same-message');

    expect(secondSession.sessionGeneration).not.toBe(firstSession.sessionGeneration);
    expect(secondWorkspace.requestId).toBe(firstWorkspace.requestId);
    expect(secondList.requestId).toBe(firstList.requestId);
    expect(secondDetail.requestId).toBe(firstDetail.requestId);
    expect(requests.isCurrentWorkspace(firstWorkspace)).toBe(false);
    expect(requests.isCurrentMessageList(firstList)).toBe(false);
    expect(requests.isCurrentMessageDetail(firstDetail)).toBe(false);
  });
});
