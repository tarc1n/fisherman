#!/usr/bin/env python3
"""
Idempotently patches a Stockfish 18 (sf_18) checkout so it embeds and evaluates
ONLY the small NNUE network (nn-37f18f62d772.nnue, ~3.4 MB) without downloading
or embedding the large ~100 MB network.
"""

import sys
from pathlib import Path


def replace_once(path: Path, old: str, new: str, label: str) -> None:
    text = path.read_text(encoding="utf-8")
    if new in text:
        print(f"  [ok] {label} (already patched)")
        return
    if old not in text:
        raise RuntimeError(f"Expected target snippet not found for {label} in {path}")
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f"Expected exactly 1 match for {label} in {path}, found {count}")
    path.write_text(text.replace(old, new, 1), encoding="utf-8")
    print(f"  [patched] {label}")


def main() -> int:
    if len(sys.argv) != 2:
        print("Usage: patch_sf_lite.py <stockfish-18-dir>", file=sys.stderr)
        return 2

    root = Path(sys.argv[1])
    if not (root / "src" / "evaluate.cpp").is_file():
        print(f"Error: {root} does not look like a Stockfish source tree", file=sys.stderr)
        return 2

    print(f"Patching Stockfish 18 Lite tree at {root}...")

    # 1. Skip fetching the big network in scripts/net.sh
    replace_once(
        root / "scripts" / "net.sh",
        "fetch_network EvalFileDefaultNameBig",
        'echo "Skipping EvalFileDefaultNameBig for Lite build"',
        "scripts/net.sh skip big network fetch",
    )

    # 2. Stub out EmbeddedNNUEBig in src/nnue/network.cpp while keeping EmbeddedNNUESmall
    replace_once(
        root / "src" / "nnue" / "network.cpp",
        """#if !defined(_MSC_VER) && !defined(NNUE_EMBEDDING_OFF)
INCBIN(EmbeddedNNUEBig, EvalFileDefaultNameBig);
INCBIN(EmbeddedNNUESmall, EvalFileDefaultNameSmall);""",
        """#if !defined(_MSC_VER) && !defined(NNUE_EMBEDDING_OFF)
const unsigned char        gEmbeddedNNUEBigData[1] = {0x0};
const unsigned char* const gEmbeddedNNUEBigEnd     = &gEmbeddedNNUEBigData[1];
const unsigned int         gEmbeddedNNUEBigSize    = 1;
INCBIN(EmbeddedNNUESmall, EvalFileDefaultNameSmall);""",
        "src/nnue/network.cpp stub big embedded NNUE",
    )

    # 3. Skip verifying/loading the big network in src/engine.cpp
    replace_once(
        root / "src" / "engine.cpp",
        '    networks->big.verify(options["EvalFile"], onVerifyNetworks);',
        '    // Lite build: big network omitted',
        "src/engine.cpp skip big network verify",
    )
    replace_once(
        root / "src" / "engine.cpp",
        '        networks_.big.load(binaryDirectory, options["EvalFile"]);',
        '        // Lite build: big network omitted',
        "src/engine.cpp skip big network load",
    )

    # 4. Always use smallnet and remove big-net re-eval fallback in src/evaluate.cpp
    replace_once(
        root / "src" / "evaluate.cpp",
        "bool Eval::use_smallnet(const Position& pos) { return std::abs(simple_eval(pos)) > 962; }",
        "bool Eval::use_smallnet(const Position&) { return true; }",
        "src/evaluate.cpp force use_smallnet",
    )
    replace_once(
        root / "src" / "evaluate.cpp",
        """    // Re-evaluate the position when higher eval accuracy is worth the time spent
    if (smallNet && (std::abs(nnue) < 277))
    {
        std::tie(psqt, positional) = networks.big.evaluate(pos, accumulators, caches.big);
        nnue                       = (125 * psqt + 131 * positional) / 128;
        smallNet                   = false;
    }""",
        """    // Lite build: stay on the small network for all positions
    (void) smallNet;""",
        "src/evaluate.cpp remove big-net fallback",
    )

    # 5. Skip clearing uninitialized big accumulator cache
    replace_once(
        root / "src" / "nnue" / "nnue_accumulator.h",
        "        big.clear(networks.big);",
        "        // Lite build: big network omitted",
        "src/nnue/nnue_accumulator.h skip big cache clear",
    )

    print("Stockfish 18 Lite patch complete.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
