import { createServer } from "../../Tie-line/node_modules/vite/dist/node/index.js";
import { createHash } from "node:crypto";
import { fileURLToPath } from "node:url";

const sourceRoot = fileURLToPath(new URL("../../Tie-line/", import.meta.url));
const server = await createServer({
  root: sourceRoot,
  configFile: false,
  cacheDir: fileURLToPath(new URL("../.source-vite-cache", import.meta.url)),
  server: { middlewareMode: true },
  appType: "custom",
});
try {
  const { generateRound } = await server.ssrLoadModule("/src/domain/generator.ts");
  const cases = [
    [0, "easy"], [1, "easy"], [2, "easy"], [3, "easy"], [5, "easy"], [11, "easy"], [97, "easy"], [1234, "easy"], [987654, "easy"], [2147483648, "easy"],
    [4, "normal"], [6, "normal"], [8, "normal"], [13, "normal"], [42, "normal"], [77, "normal"], [31337, "normal"], [20260719, "normal"], [2147483647, "normal"], [4000000000, "normal"],
    [7, "hard"], [9, "hard"], [10, "hard"], [21, "hard"], [99, "hard"], [555, "hard"], [8675309, "hard"], [123456789, "hard"], [3000000000, "hard"], [4294967295, "hard"],
  ];
  const fixed = (value) => Number(value).toFixed(6);
  const nullable = (value, transform = String) => value === undefined || value === null ? "~" : transform(value);
  const list = (values, transform = String) => values.map(transform).join(",");
  const map = (value) => nullable(value, (entries) => Object.entries(entries)
    .sort(([left], [right]) => left < right ? -1 : left > right ? 1 : 0)
    .map(([key, item]) => `${key}=${item}`)
    .join(","));
  const incidence = (value) => nullable(value, (item) =>
    `above:${item.above.map((phases) => phases.join("+")).join(";")};below:${item.below.map((phases) => phases.join("+")).join(";")}`);
  const fingerprint = (round) => {
    const phases = round.puzzle.phases.map((phase) => [
      phase.id, phase.symbol, phase.name, phase.kind, phase.required,
      nullable(phase.compositionGroupId), nullable(phase.phaseFamilyId), nullable(phase.compositionRole),
      nullable(phase.temperatureRole), nullable(phase.labelEquivalenceGroup), nullable(phase.compositionSiteId),
      nullable(phase.fixedCompositionBPercent, fixed), nullable(phase.intermediateThermalMode), nullable(phase.partialSolubility),
    ].join(":" )).join("|");
    const sites = round.puzzle.intermediateCompositions.map((site) =>
      `${site.id}:${site.label}:${fixed(site.compositionBPercent)}:${site.phaseIds.join("+")}`).join("|");
    const labels = round.puzzle.diagramLabels.map((label) => [
      label.id, label.symbol, label.name, label.phaseIds.join("+"), label.scope, label.colorPhaseId,
      nullable(label.labelEquivalenceGroup),
    ].join(":" )).join("|");
    const points = round.solution.points.map((item) =>
      `${item.roleId}:${fixed(item.point.compositionBPercent)},${fixed(item.point.temperatureCelsius)}`).join("|");
    const curves = round.solution.curves.map((curve) => [
      `${curve.startRoleId}>${curve.endRoleId}`,
      `${fixed(curve.recommendedControl.compositionBPercent)},${fixed(curve.recommendedControl.temperatureCelsius)}`,
      nullable(curve.semanticRole), nullable(curve.boundaryKind), nullable(curve.compositionSiteId), nullable(curve.fieldBoundary),
    ].join(":" )).join("|");
    const invariants = round.solution.invariants.map((item) => [
      `${item.startRoleId}>${item.interiorRoleIds.join(",")}>${item.endRoleId}`, fixed(item.temperatureCelsius),
      item.expectedAssemblage.join("+"), item.reactionType, incidence(item.incidence),
      nullable(item.reactantPhaseIds, (values) => list(values)), nullable(item.productPhaseIds, (values) => list(values)),
      map(item.phaseCompositionRoleIds), map(item.participantNotation),
    ].join(":" )).join("|");
    const fields = round.solution.expectedFields.map((item) => [
      item.role, item.expectedAssemblage.join("+"), nullable(item.expectedLabelIds, (values) => list(values)),
      `${fixed(item.witnessPoint.compositionBPercent)},${fixed(item.witnessPoint.temperatureCelsius)}`, nullable(item.texture),
    ].join(":" )).join("|");
    return [round.family, round.puzzle.id, round.puzzle.expectedFieldCount, phases, sites, labels, points, curves, invariants, fields].join("#");
  };
  const values = cases.map(([seed, difficulty]) => {
    const round = generateRound(seed, difficulty);
    const canonical = fingerprint(round);
    return {
      seed,
      difficulty,
      sha256: createHash("sha256").update(canonical).digest("hex"),
      ...(process.argv.includes("--verbose") ? { fingerprint: canonical } : {}),
    };
  });
  process.stdout.write(JSON.stringify(values, null, 2));
} finally {
  await server.close();
}
