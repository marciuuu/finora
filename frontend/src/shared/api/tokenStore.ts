type SessionExpiredListener = () => void;

let inMemoryAccessToken: string | null = null;
const expiredListeners = new Set<SessionExpiredListener>();

export const tokenStore = {
  getAccessToken(): string | null {
    return inMemoryAccessToken;
  },

  setAccessToken(token: string | null): void {
    inMemoryAccessToken = token;
  },

  clear(): void {
    inMemoryAccessToken = null;
  },

  subscribeSessionExpired(listener: SessionExpiredListener): () => void {
    expiredListeners.add(listener);
    return () => {
      expiredListeners.delete(listener);
    };
  },

  notifySessionExpired(): void {
    inMemoryAccessToken = null;
    for (const listener of expiredListeners) {
      listener();
    }
  },
};
