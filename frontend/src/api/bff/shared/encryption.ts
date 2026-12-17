import { createCipheriv, createDecipheriv, createHash, hkdfSync, randomBytes } from 'node:crypto';

/**
 * AES-256-GCM for data the BFF stores outside its process (Redis). The key is
 * derived from BFF_SESSION_SECRET, separate from the CSRF signing use.
 */
export class Encryption {
  private readonly key: Buffer;

  constructor(secret: Buffer) {
    this.key = Buffer.from(
      hkdfSync('sha256', secret, Buffer.alloc(0), 'northgate-bff/session-encryption', 32),
    );
  }

  /** base64url(iv | tag | ciphertext). The context (for example the session id) must match on open. */
  seal(plaintext: string, context: string): string {
    const iv = randomBytes(12);
    const cipher = createCipheriv('aes-256-gcm', this.key, iv);
    cipher.setAAD(Buffer.from(context));
    const ciphertext = Buffer.concat([cipher.update(plaintext, 'utf8'), cipher.final()]);
    return Buffer.concat([iv, cipher.getAuthTag(), ciphertext]).toString('base64url');
  }

  /** Null when the value was tampered with, sealed with another key or for another context. */
  open(sealed: string, context: string): string | null {
    try {
      const raw = Buffer.from(sealed, 'base64url');
      const decipher = createDecipheriv('aes-256-gcm', this.key, raw.subarray(0, 12));
      decipher.setAAD(Buffer.from(context));
      decipher.setAuthTag(raw.subarray(12, 28));
      return Buffer.concat([decipher.update(raw.subarray(28)), decipher.final()]).toString('utf8');
    } catch {
      return null;
    }
  }
}

/** Storage key for a secret identifier: the store never holds the value itself. */
export function hashKey(value: string): string {
  return createHash('sha256').update(value).digest('base64url');
}
