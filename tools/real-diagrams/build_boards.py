#!/usr/bin/env python3
"""Build Tie-Line real-system boards from CALPHAD databases.

For every system in systems.json this script

1. maps the binary T-x diagram with pycalphad's BinaryStrategy,
2. extracts typed primitives: melting points, congruent points, invariant
   reactions, liquidus / solidus / solvus / line-compound boundaries and
   sampled tie lines,
3. fits each boundary with a chain of quadratic Bezier pieces (the curve
   primitive the app draws), joined at exact equilibrium samples ("knots"),
4. polygonises the fitted geometry exactly as the app will, and classifies
   every face by running a pycalphad equilibrium at an interior witness
   point, and
5. writes one JSON board per system plus an index into the app's assets.

Fields are never authored: they are derived from the boundaries and
classified by thermodynamics. A board that fails any check is reported and
not written, so the app only ever ships boards that passed.

Usage:
    python build_boards.py                 # every enabled system
    python build_boards.py pb-sn cu-ni     # selected systems
    python build_boards.py --preview DIR   # also write PNG previews
"""
from __future__ import annotations

import argparse
import hashlib
import json
import math
import sys
import warnings
from dataclasses import dataclass, field
from fractions import Fraction
from pathlib import Path

import numpy as np

warnings.filterwarnings("ignore")

from pycalphad import Database, equilibrium, variables as v  # noqa: E402
from pycalphad.mapping import BinaryStrategy  # noqa: E402
import pycalphad  # noqa: E402
from shapely.geometry import LineString, Point, Polygon  # noqa: E402
from shapely.ops import polygonize, unary_union  # noqa: E402
from shapely.algorithms.polylabel import polylabel  # noqa: E402

HERE = Path(__file__).resolve().parent
REPO = HERE.parent.parent
DEFAULT_OUT = REPO / "app" / "src" / "main" / "assets" / "real-systems"
SCHEMA = "tie-line-real-system/1"
LOGICAL_TOP = 1100.0  # the app's internal temperature scale
SAMPLES_PER_PIECE = 20  # the app samples each quadratic at this resolution
FIT_TOLERANCE = 0.0035
MIN_FACE_AREA = 6.0  # logical units; the app drops faces smaller than 1  # max deviation, as a fraction of the frame
GREEK = ["γ", "δ", "ε", "ζ", "η", "θ", "ι", "κ", "λ", "μ", "ν", "ξ"]
SUBSCRIPT = str.maketrans("0123456789", "₀₁₂₃₄₅₆₇₈₉")
ATOMIC_MASS = {
    "AG": 107.8682, "AL": 26.9815, "AU": 196.9666, "BI": 208.9804, "C": 12.011, "CU": 63.546,
    "FE": 55.847, "GE": 72.61, "IN": 114.82, "MG": 24.305, "MN": 54.938, "NI": 58.69,
    "PB": 207.2, "SB": 121.75, "SI": 28.0855, "SN": 118.71, "TI": 47.88, "ZN": 65.39,
    "CR": 51.996, "CO": 58.9332, "LI": 6.941, "ZR": 91.224, "V": 50.9415, "PD": 106.42,
    "PT": 195.08, "TE": 127.6, "GA": 69.723, "LA": 138.9055, "Y": 88.9059,
}
ELEMENT_NAME = {
    "AG": "silver", "AL": "aluminium", "AU": "gold", "BI": "bismuth", "C": "carbon", "CU": "copper",
    "FE": "iron", "GE": "germanium", "IN": "indium", "MG": "magnesium", "NI": "nickel", "PB": "lead",
    "SB": "antimony", "SI": "silicon", "SN": "tin", "ZN": "zinc", "TE": "tellurium", "CR": "chromium",
}


class BoardError(Exception):
    """A system that cannot become a clean board."""


def el(symbol: str) -> str:
    return symbol[0] + symbol[1:].lower()


def base_phase(name: str) -> str:
    return name.split("#")[0]


# ---------------------------------------------------------------- database IO

def resolve_database(spec: dict) -> Path:
    location = spec["file"]
    if location.startswith("pycalphad:"):
        path = Path(pycalphad.__file__).parent / "tests" / "databases" / location.split(":", 1)[1]
    else:
        path = HERE / "databases" / location
    if not path.exists():
        hint = f" Download it from {spec['url']} into {path.parent}." if spec.get("url") else ""
        raise FileNotFoundError(f"Database {path.name} is missing.{hint}")
    if spec.get("sha256"):
        digest = hashlib.sha256(path.read_bytes()).hexdigest()
        if digest != spec["sha256"]:
            raise BoardError(f"{path.name} checksum {digest[:12]} does not match the manifest")
    return path


# ---------------------------------------------------------------- unit maps

@dataclass
class Frame:
    a: str
    b: str
    t_min: float  # deg C
    t_max: float
    weight: bool

    def to_display_x(self, x_mole_b: float) -> float:
        if not self.weight:
            return 100.0 * x_mole_b
        mb = x_mole_b * ATOMIC_MASS[self.b]
        ma = (1.0 - x_mole_b) * ATOMIC_MASS[self.a]
        return 100.0 * mb / (ma + mb) if ma + mb > 0 else 0.0

    def to_mole_b(self, display_x: float) -> float:
        if not self.weight:
            return display_x / 100.0
        w = display_x / 100.0
        nb = w / ATOMIC_MASS[self.b]
        na = (1.0 - w) / ATOMIC_MASS[self.a]
        return nb / (na + nb)

    def logical_t(self, t_celsius: float) -> float:
        return (t_celsius - self.t_min) / (self.t_max - self.t_min) * LOGICAL_TOP

    def celsius(self, logical: float) -> float:
        return self.t_min + logical / LOGICAL_TOP * (self.t_max - self.t_min)

    def unit(self, x: float, t: float) -> tuple[float, float]:
        """Display coordinates normalised to the unit frame."""
        return x / 100.0, (t - self.t_min) / (self.t_max - self.t_min)


# ---------------------------------------------------------------- structures

@dataclass
class Region:
    phases: tuple[str, str]
    sides: list[np.ndarray]  # two arrays of (display x, deg C), same row count, isothermal rows

    def width(self) -> np.ndarray:
        return np.abs(self.sides[0][:, 0] - self.sides[1][:, 0])


@dataclass
class Node:
    id: str
    x: float
    t: float
    kind: str
    extra: dict = field(default_factory=dict)


@dataclass
class Boundary:
    id: str
    type: str
    phase: str
    field_phases: tuple[str, str]
    start: str
    end: str
    samples: np.ndarray  # (display x, deg C), from start node to end node
    composition_site: str | None = None


# ---------------------------------------------------------------- mapping

def map_system(db: Database, frame: Frame, phases: list[str], t_step: float) -> tuple[list[Region], list[dict]]:
    comps = [frame.a, frame.b, "VA"]
    conditions = {
        v.T: (frame.t_min + 273.15, frame.t_max + 273.15, t_step),
        v.X(frame.b): (0, 1, 0.01),
        v.P: 101325,
        v.N: 1,
    }
    strategy = BinaryStrategy(db, comps, phases, conditions)
    strategy.do_map()
    regions: list[Region] = []
    for data in strategy.get_tieline_data(v.X(frame.b), v.T):
        names = tuple(d.phase for d in data.data)
        sides = []
        for d in data.data:
            xs = np.array([frame.to_display_x(float(x)) for x in d.x])
            ts = np.array(d.y, dtype=float) - 273.15
            sides.append(np.column_stack([xs, ts]))
        if len(sides[0]) < 2:
            continue
        # Orient each region so rows run from high to low temperature.
        if sides[0][0, 1] < sides[0][-1, 1]:
            sides = [s[::-1] for s in sides]
        regions.append(Region(names, sides))
    invariants = []
    for inv in strategy.get_invariant_data(v.X(frame.b), v.T):
        invariants.append({
            "phases": list(inv.phases),
            "x": [frame.to_display_x(float(x)) for x in inv.x],
            "t": float(np.mean(inv.y)) - 273.15,
        })
    return regions, invariants


def merge_fragments(regions: list[Region], tol: float = 0.05) -> list[Region]:
    """Join regions that pycalphad traced in pieces (same phase pair, touching ends)."""
    changed = True
    while changed:
        changed = False
        for i, a in enumerate(regions):
            for j, b in enumerate(regions):
                if i >= j or set(a.phases) != set(b.phases):
                    continue
                bsides = b.sides if b.phases == a.phases else b.sides[::-1]
                for flip_a, flip_b in ((False, False), (False, True), (True, False), (True, True)):
                    sa = [s[::-1] if flip_a else s for s in a.sides]
                    sb = [s[::-1] if flip_b else s for s in bsides]
                    if all(np.hypot(*(sa[k][-1] - sb[k][0]) * [1, 0.1]) < tol for k in range(2)):
                        merged = [np.vstack([sa[k], sb[k][1:]]) for k in range(2)]
                        regions[i] = Region(a.phases, merged)
                        del regions[j]
                        changed = True
                        break
                if changed:
                    break
            if changed:
                break
    return regions


def split_congruent(regions: list[Region], tol: float) -> tuple[list[Region], list[tuple[float, float, tuple]]]:
    """Split two-phase regions where the tie line shrinks to a point inside the trace.

    That point is a congruent transformation (melting maximum or minimum).
    """
    out: list[Region] = []
    congruent = []
    for region in regions:
        width = region.width()
        cuts = [i for i in range(1, len(width) - 1)
                if width[i] < tol and width[i] == min(width[max(0, i - 3):i + 4])
                and max(width[:i]) > 4 * tol and max(width[i + 1:]) > 4 * tol]
        start = 0
        for cut in cuts:
            point = region.sides[0][cut]
            congruent.append((float(point[0]), float(point[1]), region.phases))
            out.append(Region(region.phases, [s[start:cut + 1] for s in region.sides]))
            start = cut
        out.append(Region(region.phases, [s[start:] for s in region.sides]))
    return [r for r in out if len(r.sides[0]) >= 2], congruent


# ---------------------------------------------------------------- phase table

def stoichiometric(db: Database, name: str) -> bool:
    phase = db.phases[base_phase(name)]
    return all(len([c for c in sub if str(c) != "VA"]) <= 1 for sub in phase.constituents) and \
        not any(len(sub) > 1 for sub in phase.constituents)


def formula(frame: Frame, x_display: float) -> str:
    xb = frame.to_mole_b(x_display)
    ratio = Fraction(xb).limit_denominator(8)
    nb, total = ratio.numerator, ratio.denominator
    na = total - nb
    def term(sym, n):
        return el(sym) + (str(n).translate(SUBSCRIPT) if n > 1 else "")
    return term(frame.a, na) + term(frame.b, nb)


def build_phase_table(db, frame, regions, overrides) -> dict[str, dict]:
    names = sorted({base_phase(p) for r in regions for p in r.phases})
    table: dict[str, dict] = {}
    positions: dict[str, list[float]] = {n: [] for n in names}
    for region in regions:
        for k, p in enumerate(region.phases):
            positions[base_phase(p)].extend(region.sides[k][:, 0].tolist())
    intermediates = []
    for name in names:
        xs = positions[name]
        line = stoichiometric(db, name)
        lo, hi, mean = min(xs), max(xs), float(np.mean(xs))
        if name == "LIQUID":
            table[name] = {"id": "L", "symbol": "L", "name": "Liquid", "kind": "liquid"}
        elif lo < 0.02 and line:
            table[name] = {"id": frame.a.lower(), "symbol": el(frame.a), "name": f"Pure {ELEMENT_NAME.get(frame.a, el(frame.a))}", "kind": "terminal-solid"}
        elif hi > 99.98 and line:
            table[name] = {"id": frame.b.lower(), "symbol": el(frame.b), "name": f"Pure {ELEMENT_NAME.get(frame.b, el(frame.b))}", "kind": "terminal-solid"}
        elif lo < 0.02:
            table[name] = {"id": "alpha", "symbol": "α", "name": f"{el(frame.a)}-rich solid solution", "kind": "terminal-solid"}
        elif hi > 99.98:
            table[name] = {"id": "beta", "symbol": "β", "name": f"{el(frame.b)}-rich solid solution", "kind": "terminal-solid"}
        elif line:
            f = formula(frame, mean)
            table[name] = {"id": f.translate(str.maketrans("₀₁₂₃₄₅₆₇₈₉", "0123456789")).lower(), "symbol": f,
                           "name": f"{f} compound", "kind": "line-compound", "fixedComposition": round(mean, 4)}
        else:
            intermediates.append((mean, name))
    for index, (mean, name) in enumerate(sorted(intermediates)):
        symbol = GREEK[index]
        table[name] = {"id": f"phase-{index + 1}", "symbol": symbol, "name": "Intermediate solid solution",
                       "kind": "intermediate-solid-solution"}
    for name, entry in table.items():
        entry["calphad"] = name
        entry.update(overrides.get(name, {}))
    seen: dict[str, int] = {}
    for entry in table.values():
        if entry["id"] in seen:
            seen[entry["id"]] += 1
            entry["id"] += f"-{seen[entry['id']]}"
            entry["symbol"] += "′" * (seen[entry["id"].rsplit("-", 1)[0]] - 1)
        else:
            seen[entry["id"]] = 1
    return table


# ---------------------------------------------------------------- topology

class NodeSet:
    def __init__(self, frame: Frame):
        self.frame = frame
        self.nodes: list[Node] = []

    def snap_x(self, x: float) -> float:
        if x < 0.02:
            return 0.0
        if x > 99.98:
            return 100.0
        return x

    def find(self, x: float, t: float, tol_x=0.08, tol_t=None) -> Node | None:
        tol_t = tol_t if tol_t is not None else 0.0015 * (self.frame.t_max - self.frame.t_min)
        for n in self.nodes:
            if abs(n.x - x) <= tol_x and abs(n.t - t) <= tol_t:
                return n
        return None

    def add(self, prefix: str, x: float, t: float, kind: str, **extra) -> Node:
        x = self.snap_x(x)
        existing = self.find(x, t)
        if existing:
            if existing.kind in ("bottom",) and kind != "bottom":
                existing.kind = kind
            existing.extra.update(extra)
            return existing
        taken = {n.id for n in self.nodes}
        node_id = prefix if prefix.startswith("melt-") and prefix not in taken else None
        count = 1
        while node_id is None or node_id in taken:
            node_id = f"{prefix}-{count}"
            count += 1
        node = Node(node_id, x, t, kind, dict(extra))
        self.nodes.append(node)
        return node

    def rename(self, node: Node, wanted: str) -> None:
        taken = {n.id for n in self.nodes if n is not node}
        candidate, count = wanted, 2
        while candidate in taken:
            candidate = f"{wanted}-{count}"
            count += 1
        node.id = candidate


def classify_reaction(left, mid, right, regions, t, kinds) -> tuple[str, list[str], list[str]]:
    """Return (reaction type, reactants, products) for an invariant ordered by composition."""
    def pair_side(p, q):
        for r in regions:
            if {base_phase(r.phases[0]), base_phase(r.phases[1])} == {p, q}:
                tmid = float(np.mean(r.sides[0][:, 1]))
                return "below" if tmid < t else "above"
        return None
    outer = pair_side(left, right)
    liquid = lambda p: kinds[p] == "liquid"
    if outer == "below":
        reactants, products = [mid], [left, right]
        if liquid(mid) and (liquid(left) or liquid(right)):
            rtype = "monotectic"
        elif liquid(mid):
            rtype = "eutectic"
        elif liquid(left) or liquid(right):
            rtype = "catatectic"
        else:
            rtype = "eutectoid"
    elif outer == "above":
        reactants, products = [left, right], [mid]
        if liquid(left) and liquid(right):
            rtype = "syntectic"
        elif liquid(left) or liquid(right):
            rtype = "peritectic"
        else:
            rtype = "peritectoid"
    else:
        raise BoardError(f"cannot orient the invariant {left}+{mid}+{right} at {t:.1f} °C")
    return rtype, reactants, products


def check_reference(reference: dict | None, invariants: list[dict], congruent) -> None:
    """Compare the computed invariants with literature values from the manifest.

    A database can be internally consistent and still miss a phase. The
    reference list is the textbook diagram: every listed invariant must be
    found within tolerance, and no unlisted invariant may appear.
    """
    if reference is None:
        raise BoardError("no literature reference in the manifest; add one before shipping this board")
    tol = reference.get("tolerance", 6.0)
    expected = list(reference.get("invariants", []))
    remaining = list(invariants)
    for rtype, t_ref in expected:
        match = next((i for i in remaining if i["type"] == rtype and abs(i["t"] - t_ref) <= tol), None)
        if match is None:
            got = ", ".join(f"{i['type']} {i['t']:.1f}" for i in invariants) or "none"
            raise BoardError(f"expected a {rtype} near {t_ref} °C (computed: {got})")
        remaining.remove(match)
    if remaining:
        raise BoardError("unexpected invariant(s): " + ", ".join(f"{i['type']} {i['t']:.1f}" for i in remaining))
    for t_ref in reference.get("congruent", []):
        if not any(abs(t - t_ref) <= max(tol, 12.0) for _, t, _ in congruent):
            raise BoardError(f"expected a congruent point near {t_ref} °C")


# ---------------------------------------------------------------- fitting

def fit_quadratic(points: np.ndarray) -> tuple[np.ndarray, float]:
    a, b = points[0], points[-1]
    seg = np.hypot(*np.diff(points, axis=0).T)
    total = seg.sum()
    if total <= 1e-12:
        return (a + b) / 2, 0.0
    t = np.concatenate([[0], np.cumsum(seg)]) / total
    w = 2 * t * (1 - t)
    residual = points - np.outer((1 - t) ** 2, a) - np.outer(t ** 2, b)
    denom = float((w * w).sum())
    control = (residual * w[:, None]).sum(axis=0) / denom if denom > 1e-12 else (a + b) / 2
    curve = sample_quadratic(a, control, b, 64)
    error = max_deviation(points, curve)
    return control, error


def sample_quadratic(a, c, b, n):
    t = np.linspace(0, 1, n + 1)[:, None]
    return (1 - t) ** 2 * a + 2 * t * (1 - t) * c + t ** 2 * b


def max_deviation(points: np.ndarray, curve: np.ndarray) -> float:
    line = LineString(curve)
    forward = max(line.distance(Point(p)) for p in points)
    data = LineString(points) if len(points) > 1 else Point(points[0])
    back = max(data.distance(Point(p)) for p in curve)
    return max(forward, back)


def densify(points: np.ndarray, spacing: float = 0.01) -> np.ndarray:
    out = [points[0]]
    for p, q in zip(points[:-1], points[1:]):
        n = int(math.ceil(np.hypot(*(q - p)) / spacing))
        for k in range(1, n + 1):
            out.append(p + (q - p) * k / n)
    return np.array(out)


def fit_chain(unit_points: np.ndarray, tolerance: float = FIT_TOLERANCE, depth: int = 0):
    """Split recursively at the worst sample until each quadratic fits within tolerance."""
    control, error = fit_quadratic(unit_points)
    if error <= tolerance or len(unit_points) <= 3 or depth > 6:
        return [(unit_points[0], control, unit_points[-1])], error
    curve = LineString(sample_quadratic(unit_points[0], control, unit_points[-1], 64))
    d = np.array([curve.distance(Point(p)) for p in unit_points])
    interior = d[1:-1]
    split = int(np.argmax(interior)) + 1 if interior.size else len(unit_points) // 2
    # Keep pieces balanced: avoid knots that sit right next to an end.
    split = min(max(split, 2), len(unit_points) - 3) if len(unit_points) > 5 else len(unit_points) // 2
    left, el_ = fit_chain(unit_points[:split + 1], tolerance, depth + 1)
    right, er = fit_chain(unit_points[split:], tolerance, depth + 1)
    return left + right, max(el_, er)


# ---------------------------------------------------------------- board build

def build_board(system: dict, database_spec: dict, preview_dir: Path | None) -> dict:
    path = resolve_database(database_spec)
    db = Database(str(path))
    a, b = (c.upper() for c in system["components"])
    t_min, t_max = system["temperatureRange"]
    frame = Frame(a, b, float(t_min), float(t_max), system.get("composition", "wt") == "wt")
    excluded = set(system.get("excludePhases", [])) | {"GAS"}
    allowed = [p for p in db.phases if p not in excluded]
    t_step = system.get("mappingStep", 5)
    regions, raw_invariants = map_system(db, frame, allowed, t_step)
    if not regions:
        raise BoardError("pycalphad returned no two-phase regions")
    for r in regions:
        if base_phase(r.phases[0]) == base_phase(r.phases[1]):
            raise BoardError(f"miscibility gap in {base_phase(r.phases[0])} is not supported yet")
    for inv in raw_invariants:
        if len({base_phase(p) for p in inv["phases"]}) < 3:
            raise BoardError("invariant with a repeated phase is not supported yet")
    regions = merge_fragments(regions)
    span = frame.t_max - frame.t_min
    regions, congruent = split_congruent(regions, tol=0.6)
    phase_table = build_phase_table(db, frame, regions, system.get("phases", {}))
    pid = lambda name: phase_table[base_phase(name)]["id"]
    kinds = {e["id"]: e["kind"] for e in phase_table.values()}

    nodes = NodeSet(frame)
    invariants = []
    for inv in sorted(raw_invariants, key=lambda i: -i["t"]):
        order = sorted(zip(inv["x"], inv["phases"]), key=lambda z: z[0])
        ids = [pid(p) for _, p in order]
        rtype, reactants, products = classify_reaction(ids[0], ids[1], ids[2], [
            Region((pid(r.phases[0]), pid(r.phases[1])), r.sides) for r in regions], inv["t"], kinds)
        index = len(invariants) + 1
        members = []
        for x, p in order:
            entry = phase_table[base_phase(p)]
            if entry["kind"] == "line-compound":
                x = entry["fixedComposition"]
            members.append(nodes.add("invariant", x, inv["t"], "invariant", invariant=f"inv{index}", phase=entry["id"]))
        if members[1].id.startswith("invariant-"):
            nodes.rename(members[1], rtype)
        invariants.append({
            "id": f"inv{index}", "type": rtype, "t": round(inv["t"], 2),
            "phases": ids, "members": members,
            "reactants": reactants, "products": products,
        })

    check_reference(system.get("reference"), invariants, congruent)

    for x, t, phases in congruent:
        compound = next((phase_table[base_phase(p)] for p in phases if phase_table[base_phase(p)]["kind"] == "line-compound"), None)
        if compound:
            x = compound["fixedComposition"]
        kind = "congruent-melting" if "LIQUID" in [base_phase(p) for p in phases] else "congruent-transformation"
        nodes.add("congruent", x, t, kind, phases=[pid(p) for p in phases])

    boundaries: list[Boundary] = []
    tie_lines = []
    compound_intervals: dict[str, list[tuple[float, float]]] = {}
    bottom_tol = 0.004 * span

    def end_node(point: np.ndarray, other: np.ndarray, phases) -> Node:
        x, t = float(point[0]), float(point[1])
        found = nodes.find(nodes.snap_x(x), t)
        if found:
            return found
        for n in nodes.nodes:
            if n.kind.startswith("congruent") and abs(n.x - x) < 0.8 and abs(n.t - t) < 0.002 * span:
                return n
        # A trace that stops at an invariant temperature belongs to that invariant's node
        # for the same phase, even where a steep curve puts its last sample a little off.
        for inv in invariants:
            if abs(inv["t"] - t) < max(0.5, 0.001 * span):
                close = min(inv["members"], key=lambda m: abs(m.x - x))
                if abs(close.x - x) < 1.5:
                    return close
        if abs(t - frame.t_min) < bottom_tol:
            return nodes.add("bottom", x, frame.t_min, "bottom")
        if abs(point[0] - other[0]) < 0.05:
            near_edge = 0.0 if x < 0.6 else 100.0 if x > 99.4 else None
            if near_edge is not None:
                comp = a if near_edge == 0.0 else b
                kind = "melting-point" if "LIQUID" in [base_phase(p) for p in phases] else "transformation-point"
                return nodes.add(f"melt-{el(comp)}", near_edge, t, kind, component=el(comp))
            return nodes.add("critical", x, t, "critical-point")
        if abs(t - frame.t_max) < bottom_tol:
            raise BoardError(f"a two-phase field reaches the top of the window at {x:.1f}; raise temperatureRange")
        raise BoardError(f"boundary ends at ({x:.2f}, {t:.1f} °C) without an equilibrium node")

    for region in regions:
        names = [base_phase(p) for p in region.phases]
        ids = (pid(region.phases[0]), pid(region.phases[1]))
        n = len(region.sides[0])
        for frac in (0.15, 0.38, 0.62, 0.85):
            i = min(n - 1, max(0, int(round(frac * (n - 1)))))
            tie_lines.append({"phases": list(ids), "t": round(float(region.sides[0][i, 1]), 2),
                              "x": [round(float(region.sides[0][i, 0]), 3), round(float(region.sides[1][i, 0]), 3)]})
        for k in range(2):
            side, other = region.sides[k], region.sides[1 - k]
            entry = phase_table[names[k]]
            start = end_node(side[0], other[0], region.phases)
            end = end_node(side[-1], other[-1], region.phases)
            if np.all(side[:, 0] < 0.02) or np.all(side[:, 0] > 99.98):
                continue  # lies on the frame edge: a pure, insoluble terminal phase
            if entry["kind"] == "line-compound":
                compound_intervals.setdefault(entry["id"], []).append((min(start.t, end.t), max(start.t, end.t)))
                continue
            partner = names[1 - k]
            if names[k] == "LIQUID":
                btype = "liquidus"
            elif partner == "LIQUID":
                btype = "solidus"
            else:
                btype = "solvus"
            samples = side.copy()
            samples[0] = [start.x, start.t]
            samples[-1] = [end.x, end.t]
            boundaries.append(Boundary("", btype, entry["id"], ids, start.id, end.id, samples))

    for compound_id, intervals in compound_intervals.items():
        entry = next(e for e in phase_table.values() if e["id"] == compound_id)
        x = entry["fixedComposition"]
        stops = sorted({n.t for n in nodes.nodes if abs(n.x - x) < 0.08})
        for lo, hi in zip(stops[:-1], stops[1:]):
            mid = (lo + hi) / 2
            if any(i0 - 1e-6 <= mid <= i1 + 1e-6 for i0, i1 in intervals):
                top = nodes.find(x, hi)
                low = nodes.find(x, lo)
                samples = np.array([[x, hi], [x, lo]])
                boundaries.append(Boundary("", "line-compound", compound_id, (compound_id, compound_id), top.id, low.id, samples, compound_id))

    # Drop exact duplicates (the same edge traced from two regions).
    unique: list[Boundary] = []
    for bd in boundaries:
        key = frozenset((bd.start, bd.end))
        twin = next((u for u in unique if frozenset((u.start, u.end)) == key and u.phase == bd.phase and u.type == bd.type), None)
        if twin is None:
            unique.append(bd)
    boundaries = unique
    counters: dict[str, int] = {}
    for bd in boundaries:
        counters[bd.type] = counters.get(bd.type, 0) + 1
        bd.id = f"{bd.type}-{counters[bd.type]}"

    # Fit quadratic chains in unit-frame coordinates, then check that the drawn
    # geometry only meets at nodes. A crossing tightens the tolerance of the two
    # offending boundaries and refits.
    tolerance = {bd.id: FIT_TOLERANCE for bd in boundaries}

    def logical(x, t):
        return (x, frame.logical_t(t))

    def fit_all():
        knots: list[Node] = []
        fitted = []
        worst = 0.0
        for bd in boundaries:
            unit = np.array([frame.unit(x, t) for x, t in bd.samples])
            if bd.type == "line-compound":
                pieces, err = [(unit[0], (unit[0] + unit[-1]) / 2, unit[-1])], 0.0
            else:
                pieces, err = fit_chain(densify(unit, 0.004), tolerance[bd.id])
            worst = max(worst, err)
            chain_nodes = [bd.start]
            controls = []
            for i, (p0, c, p1) in enumerate(pieces):
                controls.append(c)
                if i < len(pieces) - 1:
                    knot = Node(f"knot-{len(knots) + 1}", round(p1[0] * 100.0, 4), round(frame.t_min + p1[1] * span, 3), "knot")
                    knots.append(knot)
                    chain_nodes.append(knot.id)
            chain_nodes.append(bd.end)
            fitted.append((bd, chain_nodes, controls))
        all_nodes = {n.id: n for n in nodes.nodes + knots}
        edge_lines = []
        for bd, chain, controls in fitted:
            for i, c in enumerate(controls):
                p0, p1 = all_nodes[chain[i]], all_nodes[chain[i + 1]]
                cl = (round(c[0] * 100.0, 4), frame.logical_t(round(frame.t_min + c[1] * span, 3)))
                pts = sample_quadratic(np.array(logical(p0.x, p0.t)), np.array(cl), np.array(logical(p1.x, p1.t)), SAMPLES_PER_PIECE)
                edge_lines.append((bd.id, i, LineString(pts)))
        for inv in invariants:
            left, right = inv["members"][0], inv["members"][2]
            edge_lines.append((inv["id"], 0, LineString([logical(left.x, left.t), logical(right.x, right.t)])))
        return knots, fitted, worst, all_nodes, edge_lines

    def first_crossing(edge_lines):
        frame_box = Polygon([(0, 0), (100, 0), (100, LOGICAL_TOP), (0, LOGICAL_TOP)]).buffer(1e-6)
        for name, _, line in edge_lines:
            if not frame_box.contains(line):
                return name, "frame"
        for i in range(len(edge_lines)):
            for j in range(i + 1, len(edge_lines)):
                li, lj = edge_lines[i][2], edge_lines[j][2]
                if edge_lines[i][0] == edge_lines[j][0] and abs(edge_lines[i][1] - edge_lines[j][1]) == 1:
                    shared_ok = True
                else:
                    shared_ok = False
                if not li.intersects(lj):
                    continue
                inter = li.intersection(lj)
                ends = [Point(c) for c in (li.coords[0], li.coords[-1], lj.coords[0], lj.coords[-1])]
                for g in getattr(inter, "geoms", [inter]):
                    if g.geom_type != "Point":
                        if g.length > 1e-6:
                            return edge_lines[i][0], edge_lines[j][0]
                        continue
                    if not any(g.distance(e) < 1e-6 for e in ends) and not shared_ok:
                        return edge_lines[i][0], edge_lines[j][0]
        return None

    for attempt in range(8):
        knots, fitted, worst, all_nodes, edge_lines = fit_all()
        crossing = first_crossing(edge_lines)
        if crossing is None:
            break
        tightened = False
        for name in crossing:
            if name in tolerance and tolerance[name] > 0.0003:
                tolerance[name] /= 2
                tightened = True
        if not tightened or attempt == 7:
            raise BoardError(f"fitted {crossing[0]} crosses {crossing[1]} even at tight tolerance")

    # Every node needs two incident edges unless it sits on the frame.
    degree: dict[str, int] = {}
    for bd, chain, _ in fitted:
        for i in range(len(chain) - 1):
            degree[chain[i]] = degree.get(chain[i], 0) + 1
            degree[chain[i + 1]] = degree.get(chain[i + 1], 0) + 1
    for inv in invariants:
        for k, m in enumerate(inv["members"]):
            degree[m.id] = degree.get(m.id, 0) + (1 if k in (0, 2) else 2)
    for node_id, count in degree.items():
        n = all_nodes[node_id]
        on_frame = n.x in (0.0, 100.0) or abs(n.t - frame.t_min) < 1e-6
        if count < 2 and not on_frame:
            raise BoardError(f"node {node_id} at ({n.x:.2f}, {n.t:.1f} °C) dangles")

    lines = [line for _, _, line in edge_lines]
    frame_line = LineString([(0, 0), (100, 0), (100, LOGICAL_TOP), (0, LOGICAL_TOP), (0, 0)])
    merged = unary_union(lines + [frame_line])
    faces = [f for f in polygonize(merged) if f.area > 1e-9]
    # The app discards faces under one square unit (wt% x internal temperature unit).
    # Keep a margin so every computed field survives on the device.
    too_small = [f for f in faces if f.area < MIN_FACE_AREA]
    if too_small:
        worst_face = min(too_small, key=lambda f: f.area)
        c = worst_face.representative_point()
        raise BoardError(f"a field near ({c.x:.2f}, {frame.celsius(c.y):.0f} °C) is too thin for the board "
                         f"(area {worst_face.area:.2f} < {MIN_FACE_AREA}); narrow temperatureRange or skip the system")
    total_area = sum(f.area for f in faces)
    if abs(total_area - 100.0 * LOGICAL_TOP) > 1e-3 * 100.0 * LOGICAL_TOP:
        raise BoardError(f"faces cover {total_area / (100 * LOGICAL_TOP):.4f} of the frame; a boundary is open")

    # --- classify every face with an equilibrium at its witness point
    fields = []
    phase_names = [p for p in allowed]
    comps = [a, b, "VA"]
    rng = np.random.default_rng(7)

    def assemblage(x_display: float, t_celsius: float) -> list[str]:
        xb = min(max(frame.to_mole_b(x_display), 1e-9), 1 - 1e-9)
        eq = equilibrium(db, comps, phase_names, {v.T: t_celsius + 273.15, v.P: 101325, v.N: 1, v.X(b): xb})
        stable = [str(p) for p in np.array(eq.Phase.values).ravel() if str(p)]
        return sorted({pid(p) for p in stable})

    for face in faces:
        # polylabel in an isotropic space so "deepest" means deepest on screen
        iso = Polygon([(x, y * 100.0 / LOGICAL_TOP) for x, y in face.exterior.coords])
        witness_iso = polylabel(iso, tolerance=0.01)
        wx, wy = witness_iso.x, witness_iso.y * LOGICAL_TOP / 100.0
        depth = iso.exterior.distance(witness_iso)
        phases = assemblage(wx, frame.celsius(wy))
        # Probe further interior points: one face must be one assemblage.
        minx, miny, maxx, maxy = face.bounds
        probes = 0
        attempts = 0
        while probes < 4 and attempts < 200:
            attempts += 1
            px, py = rng.uniform(minx, maxx), rng.uniform(miny, maxy)
            pt = Point(px, py)
            if not face.contains(pt):
                continue
            pt_iso = Point(px, py * 100.0 / LOGICAL_TOP)
            if iso.exterior.distance(pt_iso) < max(0.15, 0.25 * depth):
                continue  # too close to a boundary to be a fair probe of fit error
            probes += 1
            got = assemblage(px, frame.celsius(py))
            if got != phases:
                raise BoardError(f"face at ({wx:.1f}, {frame.celsius(wy):.0f} °C) is {phases} but probes {got} "
                                 f"at ({px:.1f}, {frame.celsius(py):.0f} °C)")
        if len(phases) > 2:
            raise BoardError(f"face at ({wx:.1f}, {frame.celsius(wy):.0f} °C) holds three phases")
        fields.append({"phases": phases, "witness": [round(wx, 4), round(frame.celsius(wy), 3)],
                       "depth": round(depth, 3)})

    keys = [tuple(f["phases"]) for f in fields]
    warnings_out = []
    thin = [f for f in fields if f["depth"] < 0.6]
    if thin:
        warnings_out.append(f"{len(thin)} thin field(s): " + ", ".join("+".join(f["phases"]) for f in thin))
    if len(set(keys)) != len(keys):
        dup = sorted({"+".join(k) for k in keys if keys.count(k) > 1})
        warnings_out.append("repeated assemblage (check it is split by a compound or invariant): " + ", ".join(dup))

    used = {p for f in fields for p in f["phases"]} | {bd.phase for bd in boundaries}
    phases_out = [e for e in phase_table.values() if e["id"] in used]

    board = {
        "schema": SCHEMA,
        "id": system["id"],
        "title": system["title"],
        "components": [el(a), el(b)],
        "composition": "wt%" if frame.weight else "at%",
        "axis": {"temperatureMin": frame.t_min, "temperatureMax": frame.t_max,
                 "temperatureTicks": ticks(frame.t_min, frame.t_max)},
        "featured": bool(system.get("featured", False)),
        "tags": sorted({i["type"] for i in invariants} | ({"isomorphous"} if not invariants else set())
                       | ({"line-compound"} if compound_intervals else set())),
        "source": {
            "database": database_spec["name"],
            "citation": database_spec["citation"],
            "licence": database_spec["licence"],
            "url": database_spec.get("url"),
            "sha256": hashlib.sha256(path.read_bytes()).hexdigest(),
            "generator": f"pycalphad {pycalphad.__version__}, tools/real-diagrams/build_boards.py",
            **({"note": system["note"]} if system.get("note") else {}),
        },
        "phases": phases_out,
        "nodes": [{"id": n.id, "x": n.x, "t": n.t, "kind": n.kind, **n.extra} for n in all_nodes.values()],
        "meltingPoints": [{"component": n.extra["component"], "t": n.t, "node": n.id}
                          for n in all_nodes.values() if n.kind == "melting-point"],
        "invariants": [{**{k: val for k, val in inv.items() if k != "members"},
                        "nodes": [m.id for m in inv["members"]],
                        "compositions": [m.x for m in inv["members"]]} for inv in invariants],
        "boundaries": [{
            "id": bd.id, "type": bd.type, "phase": bd.phase, "field": list(bd.field_phases),
            "nodes": chain,
            "controls": [[round(c[0] * 100.0, 4), round(frame.t_min + c[1] * span, 3)] for c in controls],
            "samples": [[round(float(x), 3), round(float(t), 2)] for x, t in thin_samples(bd.samples)],
            **({"compositionSite": bd.composition_site} if bd.composition_site else {}),
        } for bd, chain, controls in fitted],
        "tieLines": tie_lines,
        "fields": [{"phases": f["phases"], "witness": f["witness"]} for f in fields],
        "reference": system["reference"],
        "qa": {"fieldCount": len(fields), "maxFitError": round(worst, 5), "fitTolerance": FIT_TOLERANCE,
               "warnings": warnings_out},
    }
    if preview_dir:
        write_preview(board, frame, faces, preview_dir)
    return board


def thin_samples(samples: np.ndarray, limit: int = 48) -> np.ndarray:
    if len(samples) <= limit:
        return samples
    idx = np.unique(np.linspace(0, len(samples) - 1, limit).round().astype(int))
    return samples[idx]


def ticks(lo: float, hi: float) -> list[float]:
    span = hi - lo
    for step in (25, 50, 100, 200, 250, 500):
        if span / step <= 8:
            break
    first = math.ceil(lo / step) * step
    return [float(t) for t in np.arange(first, hi + 1e-9, step)]


# ---------------------------------------------------------------- preview

def write_preview(board, frame, faces, directory: Path):
    import matplotlib
    matplotlib.use("Agg")
    import matplotlib.pyplot as plt
    directory.mkdir(parents=True, exist_ok=True)
    fig, ax = plt.subplots(figsize=(6, 5), dpi=110)
    nodes = {n["id"]: n for n in board["nodes"]}
    palette = plt.get_cmap("tab20")
    for i, f in enumerate(board["fields"]):
        ax.annotate("+".join(next(p["symbol"] for p in board["phases"] if p["id"] == q) for q in f["phases"]),
                    (f["witness"][0], f["witness"][1]), ha="center", va="center", fontsize=8)
    for i, face in enumerate(faces):
        xs, ys = face.exterior.xy
        ax.fill(xs, [frame.celsius(y) for y in ys], color=palette(i % 20), alpha=0.25, lw=0)
    for bd in board["boundaries"]:
        s = np.array(bd["samples"])
        ax.plot(s[:, 0], s[:, 1], color="0.6", lw=3, alpha=0.5)
        for i, c in enumerate(bd["controls"]):
            p0, p1 = nodes[bd["nodes"][i]], nodes[bd["nodes"][i + 1]]
            q = sample_quadratic(np.array([p0["x"], p0["t"]]), np.array(c), np.array([p1["x"], p1["t"]]), 24)
            ax.plot(q[:, 0], q[:, 1], color="k", lw=1)
    for inv in board["invariants"]:
        l, r = nodes[inv["nodes"][0]], nodes[inv["nodes"][2]]
        ax.plot([l["x"], r["x"]], [l["t"], r["t"]], color="tab:red", lw=1.2)
    for tl in board["tieLines"]:
        ax.plot(tl["x"], [tl["t"], tl["t"]], color="tab:green", lw=0.5, alpha=0.6)
    for n in board["nodes"]:
        if n["kind"] != "knot":
            ax.plot(n["x"], n["t"], "o", ms=3, color="tab:blue")
    ax.set_xlim(0, 100)
    ax.set_ylim(frame.t_min, frame.t_max)
    ax.set_xlabel(f"{board['composition']} {board['components'][1]}")
    ax.set_ylabel("T (°C)")
    ax.set_title(f"{board['title']} · {board['qa']['fieldCount']} fields")
    fig.tight_layout()
    fig.savefig(directory / f"{board['id']}.png")
    plt.close(fig)


# ---------------------------------------------------------------- main

def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("systems", nargs="*", help="system ids to build (default: all enabled)")
    parser.add_argument("--manifest", type=Path, default=HERE / "systems.json")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    parser.add_argument("--preview", type=Path, default=None, help="directory for PNG previews")
    args = parser.parse_args(argv)

    manifest = json.loads(args.manifest.read_text(encoding="utf-8"))
    databases = {k: {"name": k, **d} for k, d in manifest["databases"].items()}
    selected = [s for s in manifest["systems"] if (s["id"] in args.systems if args.systems else s.get("enabled", True))]
    args.out.mkdir(parents=True, exist_ok=True)
    index_path = args.out / "index.json"
    index = json.loads(index_path.read_text(encoding="utf-8")) if index_path.exists() else {"schema": SCHEMA, "systems": []}
    entries = {e["id"]: e for e in index["systems"]}
    failures = 0
    for system in selected:
        try:
            board = build_board(system, databases[system["database"]], args.preview)
        except FileNotFoundError as error:
            print(f"skip  {system['id']:<10} {error}")
            continue
        except BoardError as error:
            failures += 1
            print(f"FAIL  {system['id']:<10} {error}")
            # Never leave a stale board behind for a system that no longer passes.
            entries.pop(system["id"], None)
            (args.out / f"{system['id']}.json").unlink(missing_ok=True)
            continue
        (args.out / f"{board['id']}.json").write_text(json.dumps(board, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
        entries[board["id"]] = {
            "id": board["id"], "title": board["title"], "components": board["components"],
            "featured": board["featured"], "fieldCount": board["qa"]["fieldCount"], "tags": board["tags"],
            "file": f"{board['id']}.json",
        }
        note = "; ".join(board["qa"]["warnings"])
        print(f"ok    {board['id']:<10} {board['qa']['fieldCount']:>2} fields, {len(board['invariants'])} invariants, "
              f"fit {board['qa']['maxFitError']:.4f}{'  ! ' + note if note else ''}")
    order = {s["id"]: i for i, s in enumerate(manifest["systems"])}
    index["systems"] = sorted(entries.values(), key=lambda e: (not e["featured"], order.get(e["id"], 1e9), e["id"]))
    index_path.write_text(json.dumps(index, ensure_ascii=False, indent=1) + "\n", encoding="utf-8")
    return 1 if failures else 0


if __name__ == "__main__":
    sys.exit(main())
