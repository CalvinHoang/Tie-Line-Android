# Real phase diagram pipeline

`build_boards.py` turns CALPHAD thermodynamic databases into the real-system
boards the app loads from `app/src/main/assets/real-systems/`. Nobody draws a
board by hand: every boundary, invariant and field comes out of a pycalphad
calculation, and every board is checked before it is written.

```bash
pip install -r requirements.txt
python build_boards.py                      # every enabled system
python build_boards.py pb-sn cu-ni          # selected systems
python build_boards.py --preview preview    # also write PNG previews to review
```

## What a board holds

Each board is typed primitives in real units (°C and wt% or at% of the
right-hand component):

| Primitive | Where |
| --- | --- |
| Pure-component melting points | `meltingPoints`, nodes of kind `melting-point` |
| Invariant reactions (type, temperature, the three phase compositions, reactants and products) | `invariants` |
| Congruent and critical points | nodes of kind `congruent-melting`, `critical-point` |
| Liquidus, solidus, solvus and line-compound boundaries | `boundaries` (`type`), with the raw equilibrium `samples` and a quadratic chain (`nodes` + `controls`) the app draws |
| Tie lines | `tieLines`, four per two-phase field |
| Phase fields | `fields`, each with its assemblage and an interior witness point |

Game modes pick which primitive to hide: the labelling round hides field
assemblages, drawing practice hides the liquidus. Placing invariants, solvus
lines or reading tie lines can use the same files.

## Checks a board must pass

1. pycalphad maps the diagram (`BinaryStrategy`); two-phase regions become
   boundaries, invariants become horizontals with three nodes.
2. Every boundary ends on an equilibrium node (melting point, invariant,
   congruent or critical point, or the bottom of the window). No node dangles.
3. Each boundary is fitted with quadratic pieces to within 0.35 % of the frame.
   If fitted curves cross, the two offenders are refitted tighter.
4. The fitted geometry is polygonised the way the app does it. Faces must tile
   the frame and be larger than the app's minimum face area.
5. Every face is classified by a pycalphad equilibrium at its deepest interior
   point, then probed at four more interior points. One face, one assemblage.
6. The invariants are compared with literature values in `systems.json`
   (`reference`). A database that is consistent but missing a phase fails here.

A system that fails is reported and its old board, if any, is removed.

## Sources and licences

`systems.json` records, per database, the citation, the licence terms and
where the file comes from. The TDB files are not committed or shipped; only
computed boundaries are. Databases from the pycalphad test suite are found
automatically. Others go in `databases/` (ignored by git), for example the
NIST solder database, which is a US Government work:

```
tools/real-diagrams/databases/NIST-solder.tdb   # from metallurgy.nist.gov/phase/solder/
```

Systems whose database is missing are skipped, not failed.

## Adding a system

Add an entry to `systems` with the components, database, temperature window,
optional phase names, and a `reference` with the literature invariants, then
run the script and look at the preview. `disabledReason` documents systems
that do not pass yet.
