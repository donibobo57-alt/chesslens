# Third-party notices

Stockfish 11 — Copyright (C) 2004–2020 the Stockfish developers (see Stockfish-sf_11/AUTHORS). GNU General Public License version 3. Complete unmodified sources and license are included under Stockfish-sf_11. https://stockfishchess.org/ ; https://github.com/official-stockfish/Stockfish/tree/sf_11

AndroidX Activity, Compose, Material3 and DataStore — The Android Open Source Project, Apache License 2.0. https://android.googlesource.com/platform/frameworks/support/

Kotlin standard library and kotlinx.coroutines — JetBrains and contributors, Apache License 2.0. https://github.com/JetBrains/kotlin ; https://github.com/Kotlin/kotlinx.coroutines

Full Apache-2.0 text is in APACHE-2.0.txt. Dependency archive license metadata is also retained by the Android build where provided. Gradle wrapper is Apache-2.0, copyright Gradle Inc. and contributors. Android SDK/NDK are build tools, not included in the source archive. Native Stockfish uses NDK libc++ (Apache-2.0 with LLVM exceptions; see LLVM-LICENSE.txt).

Neo recognition references — Chess.com Neo piece artwork, copyright Chess.com. The Neo name and artwork are not claimed as original ChessLens work and are not relicensed under the ChessLens GPL. Reference PNGs are kept in test resources for reproducible recognition tests, not drawn as game artwork. Numeric matching templates in assets/neo.bin are derived from those references. This is an independent personal training tool, not affiliated with Chess.com.
Reference collection: https://assets-themes.chess.com/image/ejgfv/150/{wp,wn,wb,wr,wq,wk,bp,bn,bb,br,bq,bk}.png
Retrieved mirror: https://github.com/GiorgioMegrelli/chess.com-boards-and-pieces/tree/v2.x/pieces/ejgfv (2026-12-11).

Tesseract4Android 4.8.0 (Apache 2.0), https://github.com/adaptech-cz/Tesseract4Android/tree/4.8.0
Tesseract and English tessdata_fast (Apache 2.0), https://github.com/tesseract-ocr/tessdata_fast
Leptonica, libjpeg and libpng are included by Tesseract4Android. See bundled third-party notices.

Stockfish 1.0, 2.0, 3–10 and 12–19. Copyright the respective Stockfish contributors, GNU GPLv3. Bundled sources, credits and license files are in engines/Stockfish-sf_* from https://github.com/official-stockfish/Stockfish. Android port changes in 1.2.0 exclude the Windows-only timeofday implementation in 1.0 and constrain the enum operator templates in 2.0 for Clang. Versions 12–16 use classical evaluation. Versions 17–19 include the official network data from https://github.com/official-stockfish/networks. With the source archive extracted, run python3 engines/extract.py path/to/ChessLens.apk to restore and verify the embedded networks. Set ANDROID_NDK_HOME to NDK 27.2.12479018 and run bash engines/build.sh VERSION for each additional major version, then package-source.py before building. Stockfish 11 uses build-native.sh as before.

Discord and TikTok marks via Simple Icons 16.40.0 (CC0), https://simpleicons.org. Trademarks belong to their respective owners.
