## 1. Backend

- [x] 1.1 `GET /rest/screen-events` with JAX-RS SSE behind `ScreenEventConnection`
- [x] 1.2 Heartbeat, resync and sign-out as a closed stream and named events
- [x] 1.3 403 from `RequestAuthorizationFilter` without a logged-in user; async servlet filters; `web.xml`
- [x] 1.4 Remove the websocket endpoint, handshake interceptor and heartbeat frame

## 2. Frontend

- [x] 2.1 `ScreenEventStreamService` with a native `EventSource` that reconnects by itself

## 3. Platform

- [x] 3.1 Chart 1.0.419: nginx location `/rest/screen-events` without buffering
- [x] 3.2 ADR 0029

## 4. Verification

- [x] 4.1 Unit tests and specs of the stream, the registry, the heartbeat and the filter
- [x] 4.2 Integration tests read the stream with okhttp-sse
