#!/usr/bin/env python3
"""Export every (newest-version) decrypted Oura TorchScript model to the PyTorch
lite-interpreter (`.ptl`) format used by on-device runtimes (iOS/Android).

This is the iOS spike's go/no-go: the shipped models are full TorchScript
pipelines (pre/post-processing + validators baked into the graph) that do NOT
convert to Core ML — they use int64 timestamps, data-dependent control flow and
multi-tensor tuple outputs. The lite interpreter runs the *same* TorchScript
bytecode, so nothing is reimplemented or lost.

Outputs land in `notes/models/mobile/<name>.ptl` (gitignored, like the models).

Usage:
    python tools/export_mobile.py            # export all
    python tools/export_mobile.py automatic_activity_detection_3_1_11
    python -m unittest discover -s tools -p test_mobile_activity.py  # parity check
"""
import argparse
import sys
import warnings
from pathlib import Path

warnings.filterwarnings("ignore")
import torch

REPO = Path(__file__).resolve().parent.parent
MODELS = REPO / "notes" / "models"
OUT = MODELS / "mobile"

# newest version per family (same list as inspect_models.py)
NEWEST = [
    "automatic_activity_detection_3_1_11",
    "atlas_2_1_0",
    "awhr_imputation_1_2_0",
    "awhr_profile_selector_1_0_1",
    "cumulative_stress_1_2_2",
    "cva_2_1_0",
    "cva_calibrator_1_3_0",
    "daily_medians_1_1_0",
    "daily_short_term_baselines_1_1_0",
    "dhrv_imputation_1_1_0",
    "energy_expenditure_1_0_0",
    "halite_1_2_0",
    "illness_detection_0_5_1",
    "insomnia_0_1_4",
    "meal_timing_0_1_0",
    "popsicle_1_6_0",
    "pregnancy_biometrics_0_4_0",
    "sleepnet_bdi_0_4_0",
    "sleepnet_moonstone_1_2_0",
    "sleepstaging_2_6_0",
    "step_counter_1_3_0",
    "steps_motion_decoder_2_0_0",
    "stress_daytime_sensing_1_1_0",
    "stress_resilience_2_2_1",
    "training_stress_score_0_2_1",
    "whr_2_7_1",
]


def repair_activity_empty_peaks(model):
    """Repair AAD 3.1.11's scripted find_peaks(<3 samples) empty-list type.

    The source uses torch.tensor([], dtype=int64), serialized as List[Tensor].
    Both full TorchScript and the lite runtime reject that list before applying
    dtype. An empty List[int] produces the intended empty int64 tensor. Inline
    helper calls so the repaired branch is part of the exported forward graph;
    weights, thresholds, and nonempty peak detection remain unchanged.
    """
    torch._C._jit_pass_inline(model.forward.graph)
    repaired = 0

    def visit(block):
        nonlocal repaired
        for node in block.nodes():
            for child in node.blocks():
                visit(child)
            if node.kind() != "aten::tensor":
                continue
            source = node.inputsAt(0).node()
            if (source.kind() == "prim::ListConstruct"
                    and not list(source.inputs())
                    and str(source.output().type()) == "List[Tensor]"
                    and node.inputsAt(1).toIValue() == 4):  # ScalarType::Long
                source.output().setType(torch._C.ListType.ofInts())
                repaired += 1

    visit(model.forward.graph)
    if repaired != 1:
        raise RuntimeError(f"AAD empty-peak repair expected one branch, found {repaired}")
    torch._C._jit_pass_lint(model.forward.graph)
    return model


def _resolve_versions(names):
    """Pin every family in NEWEST to the newest <family>_<version>.pt actually
    present in notes/models — the same "newest per family" resolution the Rust
    find_model() helpers use. A hardcoded list goes stale the day a firmware
    ships a new model; the disk is the source of truth."""
    import re as _re

    resolved = []
    for name in names:
        fam = _re.sub(r"(_\d+)+$", "", name)
        cands = []
        for path in MODELS.glob(f"{fam}_*.pt"):
            m = _re.fullmatch(rf"{fam}_((?:\d+_)+\d+)", path.stem)
            if m:
                cands.append((tuple(int(v) for v in m.group(1).split("_")), path.stem))
        resolved.append(max(cands)[1] if cands else name)
    return resolved


def export_one(name):
    src = MODELS / f"{name}.pt"
    if not src.exists():
        return name, None, "file missing"
    try:
        if name.startswith("sleepstaging_"):
            # NSSA calls oura_ops::* custom ops: register their schemas so the graph
            # loads. The .ptl keeps the op names; the iOS app provides them natively
            # (TorchBridge.mm + NssaOps.c).
            import nssa_ops  # noqa: F401
        m = torch.jit.load(str(src), map_location="cpu").eval()
        if name.startswith("automatic_activity_detection_"):
            m = repair_activity_empty_peaks(m)
        dst = OUT / f"{name}.ptl"
        m._save_for_lite_interpreter(str(dst))
        return name, dst.stat().st_size, None
    except Exception as e:
        msg = (str(e).strip().splitlines() or ["<no message>"])[0]
        return name, None, msg[:100]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("models", nargs="*", metavar="MODEL", help="Model names; defaults to all newest versions")
    args = parser.parse_args()
    names = args.models or list(NEWEST)
    import re as _re
    fams = {_re.sub(r"(_\d+)+$", "", n) for n in NEWEST}
    unknown = [n for n in names if _re.sub(r"(_\d+)+$", "", n) not in fams]
    if unknown:
        parser.error(f"unknown models: {', '.join(sorted(unknown))}")
    names = _resolve_versions(names)
    OUT.mkdir(parents=True, exist_ok=True)
    print(f"bytecode version: {torch._C._get_max_operator_version()} (torch {torch.__version__})")
    ok = fail = 0
    total = 0
    for name in names:
        n, sz, err = export_one(name)
        if err or sz is None:
            print(f"  FAIL {n:42s}: {err or 'unknown'}")
            fail += 1
        else:
            print(f"  ok   {n:42s} -> {sz/1e6:6.2f} MB")
            ok += 1
            total += sz
    print(f"\n{ok} exported ({total/1e6:.1f} MB total), {fail} failed -> {OUT}")
    return 0 if fail == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
