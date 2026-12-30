/**
 * Firebase-backed session. This module (and everything under
 * `@/lib/firebase`) must only ever be reached through a dynamic `import()`
 * guarded by `VITE_AUTH_MODE !== 'guest'`, so guest builds never load or
 * initialise the Firebase SDK (contract §1).
 */
import { onAuthStateChanged, signOut, type User as FirebaseUser } from 'firebase/auth';
import { auth } from '@/lib/firebase';

export function subscribeFirebaseAuth(onChange: (user: FirebaseUser | null) => void): () => void {
  return onAuthStateChanged(auth, onChange);
}

export function firebaseSignOut(): Promise<void> {
  return signOut(auth);
}
