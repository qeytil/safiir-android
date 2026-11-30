# Device test matrix — TECNO CAMON 40

Target device: TECNO CAMON 40 (MediaTek Helio G100, Mali-G57 class).

> Status: **NOT YET RUN ON HARDWARE.** The rows below are the acceptance tests to execute. Fill in real results; do not claim a pass without evidence.

## Preflight / build

| Test | Expected | Result |
|---|---|---|
| Debug APK installs and launches | App opens to workspace | Pending |
| Device preflight screen populates | Manufacturer/model/API/GL/encoder fields | Pending |
| H.264 540p encoder | available | Pending |
| H.264 720p encoder | available | Pending |
| H.264 1080p encoder | available (gates High profile) | Pending |

## UI / keyboard

| Test | Expected | Result |
|---|---|---|
| Main screen fits portrait display | All regions visible | Pending |
| Keyboard open keeps preview+playback+composer visible | No overlap, composer above IME | Pending |
| Font scale 1.2 | No clipped controls | Pending |
| Conversation scrolls independently | Lazy list scrolls | Pending |
| Stop button cancels generation | Stream + tools stop | Pending |

## Provider / keys

| Test | Expected | Result |
|---|---|---|
| Add provider + 3 keys | Saved, masked after reopen | Pending |
| Persisted DB/file is ciphertext only | No plaintext key on disk | Pending |
| Mock 401 | Next key used | Pending (unit-level logic present) |
| Quota 429 | Next key used | Pending (unit-level logic present) |
| Rate-limit 429 | Alternate key + cooldown | Pending |
| Invalid model 400 | Stop, no rotation | Pending |
| Unsupported tools 400 | One JSON-mode retry | Pending |

## Graphics / agent

| Test | Expected | Result |
|---|---|---|
| Prompt creates a scene | Preview shows content | Pending |
| Follow-up refines same scene | Scene patched, not reset | Pending |
| Deterministic seek | Same time -> same frame | Unit-tested; device Pending |

## Export

| Test | Expected | Result |
|---|---|---|
| Draft MP4 exports and plays | Valid H.264, correct size | Pending |
| Standard MP4 exports and plays | Valid H.264, correct size | Pending |
| High only if encoder probe passes | Gated | Pending |
| Duration within one frame | Matches project | Pending |
| Cancel leaves no corrupt file | Temp deleted | Pending |
| Export offline after generation | Works | Pending |

## CI

| Run | Commit | Result |
|---|---|---|
| Android CI | (latest) | See Actions tab |
