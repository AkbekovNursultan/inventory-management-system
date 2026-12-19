# Browser client

A small React + TypeScript client for signing in, products, locations, receipts, stock and user creation. It
exists to exercise the main flows; it has no Russian translation yet and does not cover issues or transfers.

## Run for development

1. Start PostgreSQL and the API (see the root `README.md`), with the bootstrap administrator variables set on the
   first run.
2. In this directory:

```bash
npm ci
npm run dev
```

Open the address Vite prints (normally <http://localhost:5173>). Requests to `/api` are proxied to
`http://localhost:8080`; set `API_URL` to use another API address.

## Build

```bash
npm run build     # type-checks, then writes dist/
npm run preview   # serves dist/ with the same /api proxy
```

In a real deployment, serve `dist/` and the API from the same origin, for example behind a reverse proxy.
