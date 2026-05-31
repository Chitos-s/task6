# RAMApp4

Android app for browsing Rick and Morty characters with reactive list state built on `Flow`, local caching in `Room`, and a `Cache only` mode stored in `DataStore`.

## Key points

- The catalog state is assembled from multiple real sources:
  - selected filters,
  - current page,
  - `Cache only` preference,
  - local Room cache,
  - remote API response.
- A successful API response is rendered immediately and does not wait for a Room re-emit.
- Network failure does not silently masquerade as success:
  - if cache exists, cached content stays visible with a status message,
  - if cache is empty, the screen stays in `Error`.

## Architecture

- `CharacterViewModel`
  - owns UI-facing state,
  - handles filters, page changes, retry, and detail loading,
  - delegates catalog assembly to the data layer.

- `CharacterCatalogService`
  - combines online and cache-only scenarios,
  - saves fresh remote data to Room,
  - returns a ready-to-render catalog stream.

- `CharacterStorageService`
  - manages local cache access,
  - provides paged and filtered Room flows,
  - uses SQL-side filtering for `Cache only`.

- `FilterStateService`
  - persists last used filters,
  - persists current page and total page count.

## Offline behavior

- Normal mode:
  - cached content may be shown while network loading is in progress,
  - fresh remote content replaces it immediately after success.

- `Cache only` mode:
  - API is not called,
  - Room provides locally filtered content,
  - page count is calculated from cached rows.

- Character detail:
  - network is tried first,
  - local cached item by `id` is used as fallback.

## Main UI states

- `Loading`
- `Error`
- `Empty`
- `Content`
