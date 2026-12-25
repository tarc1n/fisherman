# Third-Party Licenses & Notices

This project includes or integrates the following third-party software and model weights.

## Stockfish
- **License:** GNU General Public License v3.0 (GPL-3.0)
- **Source:** https://github.com/official-stockfish/Stockfish
- **Usage:** Bundled Stockfish 18 Lite (`arm64-v8a`) and optional downloadable Stockfish 19 Full NNUE engine.

## ChessCam MobileNetV4 v6 INT8 Weights
- **License:** MIT License
- **Source:** https://huggingface.co/PBatch23888/chesscam-mobilenetv4
- **Usage:** `app/src/main/assets/vision/chesscam-mobilenetv4-320-v6-cal-int8.tflite` (on-device 3D board & piece recognition).
- **Upstream encoder note:** Built with MobileNetV4 components from `timm` (Apache License 2.0).

## 2D Chess Tile CNN Weights & Gradient-Peak Grid Detector
- **License:** MIT License
- **Copyright:** © 2026 Danubian Research AG, Zug, Switzerland
- **Algorithm heritage:** Gradient-peak grid detector originally inspired by `Elucidation/tensorflow_chessbot` (MIT License).
- **Usage:** `app/src/main/assets/vision/chess-tiles-v2.onnx` and `app/src/main/assets/vision/chess-tiles-print-v1.onnx`, evaluated by our pure-Kotlin tile CNN and grid detector.
- **Note:** No third-party product names or logos are used in this application.

## LiteRT (TensorFlow Lite Runtime)
- **License:** Apache License 2.0
- **Source:** https://ai.google.dev/edge/litert

## OkHttp, Kotlinx Coroutines, Kotlinx Serialization, Jetpack Compose, CameraX
- **License:** Apache License 2.0
