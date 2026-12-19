import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// The API is proxied so the browser sees one origin: the session and CSRF cookies work without CORS.
const env = (globalThis as { process?: { env: Record<string, string | undefined> } }).process?.env
const proxy = { '/api': env?.API_URL ?? 'http://localhost:8080' }

export default defineConfig({
  plugins: [react()],
  server: { proxy },
  preview: { proxy, host: '127.0.0.1' },
})
