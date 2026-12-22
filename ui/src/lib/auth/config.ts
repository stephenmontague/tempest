/**
 * Auth configuration stub for Tempest UI.
 * Currently configured with no authentication for demo/development purposes.
 *
 * When you're ready to add authentication, replace this with NextAuth config.
 */

// Route handlers kept so the auth API route still compiles while auth is disabled.
export const handlers = {
  GET: async () => new Response("Auth disabled", { status: 200 }),
  POST: async () => new Response("Auth disabled", { status: 200 }),
};

// No-op stand-ins for the NextAuth helpers, so callers keep working while auth is disabled.
export const auth = async () => null;
export const signIn = async () => {};
export const signOut = async () => {};
