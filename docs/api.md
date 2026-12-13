---
layout: default
title: API Reference — PureShell
---

# API Reference

## Base URL

```
http://localhost:8795
```

Default port: **8795** (configurable in settings)

## Authentication

All endpoints require Bearer token authentication.

```http
Authorization: Bearer <token>
```

Or query parameter:
```
GET /health?token=<token>
```

Token is auto-generated on first run, stored in SharedPreferences, viewable in Settings.

## Endpoints

### GET /health

Health check endpoint.

**Response:**
```json
{
  "ok": true,
  "service": "deepsync"
}
```

### GET /status

Returns sync status and system info.

**Response:**
```json
{
  "github": "ok",
  "gitlab": "missing",
  "memory": "ok",
  "storage": "ok",
  "lastSavepoint": "2026-12-13_070814",
  "adbEndpoint": "192.168.1.68:35017",
  "shizuku": "up",
  "apiPort": 8795
}
```

### GET /tools

List available sync tools.

**Response:**
```json
{
  "tools": [
    "github_sync",
    "gitlab_sync", 
    "memory_sync",
    "savepoint",
    "endpoint_sync",
    "shizuku"
  ]
}
```

### POST /tool/<name>

Run a sync tool by name.

**Request:**
```http
POST /tool/github_sync
```

**Response:**
```json
{
  "tool": "github_sync",
  "result": "sync 20261213_072307\nHEAD is now at 432558f auto scan 20261213_070914\n... (output)"
}
```

Available tools:
- `github_sync` — Push memory repo to GitHub
- `gitlab_sync` — Push memory repo to GitLab  
- `memory_sync` — Regenerate maps, verify, commit
- `savepoint` — Tag, tarball, push mirrors
- `endpoint_sync` — Update ADB endpoint
- `shizuku` — Start Shizuku server

### GET /endpoint

Get current ADB wireless endpoint.

**Response:**
```json
{
  "endpoint": "192.168.1.68:35017"
}
```

### POST /endpoint

Set ADB wireless endpoint.

**Request:**
```http
POST /endpoint
Content-Type: application/json

{"endpoint": "192.168.1.68:5555"}
```

Or form:
```
endpoint=192.168.1.68:5555
```

**Response:**
```json
{
  "endpoint": "192.168.1.68:5555",
  "ok": true
}
```

### POST /shizuku

Start Shizuku privileged server.

**Response:**
```json
{
  "result": "shizuku_up.sh (rc=0)"
}
```

## Authentication

### Header (Preferred)
```
Authorization: Bearer 5d241205bbbbf64c6c3ecd92ab8d6f4d
```

### Query Parameter
```
GET /health?token=5d241205bbbbf64c6c3ecd92ab8d6f4d
```

Token is case-sensitive. Case-insensitive scheme matching per RFC 7235.

### Token Management

- Auto-generated on first run (16 bytes = 32 hex chars)
- Stored in `SharedPreferences` (`deepsync_prefs.xml`)
- Viewable in Settings → API Token
- Regenerate by deleting `api_token` from prefs

## Error Responses

| Code | Meaning |
|------|---------|
| 200 | OK |
| 400 | Bad Request |
| 401 | Unauthorized (missing/invalid token) |
| 404 | Not Found |
| 405 | Method Not Allowed |
| 500 | Internal Server Error |

Error format:
```json
{"error": "unauthorized"}
```

## Examples

### Health Check
```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8795/health
# {"ok":true,"service":"deepsync"}
```

### Run Sync
```bash
curl -X POST -H "Authorization: Bearer $TOKEN" \
  http://localhost:8795/tool/memory_sync
```

### Check Status
```bash
curl -H "Authorization: Bearer $TOKEN" http://localhost:8795/status | jq
```

### Run Tool
```bash
curl -X POST -H "Authorization: Bearer $TOKEN" \
  http://localhost:8795/tool/memory_sync
```

### Set ADB Endpoint
```bash
curl -X POST -H "Authorization: Bearer $TOKEN" \
  -H "Content-Type: application/json" \
  -d '{"endpoint":"192.168.1.68:5555"}' \
  http://localhost:8795/endpoint
```

### Start Shizuku
```bash
curl -X POST -H "Authorization: Bearer $TOKEN" \
  http://localhost:8795/shizuku
```

## SDK Examples

### Kotlin
```kotlin
val client = OkHttpClient()
val request = Request.Builder()
    .url("http://localhost:8795/health")
    .addHeader("Authorization", "Bearer $token")
    .build()

client.newCall(request).enqueue { call, response ->
    println(response.body?.string())
}
```

### Python
```python
import requests

headers = {"Authorization": f"Bearer {token}"}
r = requests.get("http://localhost:8795/health", headers=headers)
print(r.json())
```

### Shell
```bash
TOKEN="5d241205bbbbf64c6c3ecd92ab8d6f4d"
curl -H "Authorization: Bearer $TOKEN" http://localhost:8795/health
```

## Error Handling

| Code | Cause | Action |
|------|-------|--------|
| 401 | Missing/invalid token | Check token, regenerate if needed |
| 404 | Wrong path | Check endpoint spelling |
| 405 | Wrong method | Use POST for /tool/, /endpoint, /shizuku |
| 500 | Server error | Check logcat, retry |

## Rate Limits

No explicit rate limits. Recommended: max 10 req/s.

## Security

- Loopback only by default
- LAN binding opt-in (Settings → Bind LAN)
- Token required for all endpoints
- Constant-time token comparison
- No unauthenticated state
EOF