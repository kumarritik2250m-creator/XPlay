# Architecture

XPlay is a single-module, single-activity Compose app.

```mermaid
flowchart LR
  UI["Compose screens<br/>MainActivity"] --> REPO["MediaRepository"]
  REPO --> MS["MediaStore scanner"]
  REPO --> DB[("Room")]
  UI --> VP["Video player<br/>ExoPlayer"]
  UI --> AC["AudioPlaybackController"]
  AC --> SVC["XPlayAudioService<br/>MediaSession"]
  UI --> VM["VaultManager<br/>Keystore AES-GCM"]
  UI --> NET["Wi-Fi Drop server<br/>SMB data source"]
```

| Area | Main files |
|---|---|
| Entry and navigation | `MainActivity.kt`, `XPlayApp.kt` |
| Library | `data/mediastore`, `data/repository`, `data/db` |
| Playback | `playback/`, `ui/player/` |
| Vault | `data/vault/VaultManager.kt`, `ui/vault/` |
| Network | `network/`, `ui/me/NetworkStreamScreen.kt`, `ui/me/WiFiDropScreen.kt` |

Design tokens and reference screens are described in [`SPEC.md`](../SPEC.md).
