# Architecture (Phase 1)
- MainActivity (Compose): languages, model download, self-test, start/stop, permissions flow.
- CaptureService: foreground service, owns MediaProjection, bubble, overlay, pipeline job (cancellable).
- ScreenCapturer: one VirtualDisplay + ImageReader, latest-frame buffer, resize on rotation.
- OcrEngine interface (MlKitLatinOcr); Translator2 (ML Kit + LRU cache + language-id).
- OverlayView: draws translated text boxes. Geometry: pure helpers with unit tests.
Decisions: SharedPreferences for now (DataStore planned Phase 3); Hilt/Room deferred until needed; hide-and-capture for self-exclusion; overlay alpha 0.8 for Android 12+ touch pass-through rule.
