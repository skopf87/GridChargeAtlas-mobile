#!/usr/bin/env node
// Erzeugt die App-Daten (offline) aus dem Datenstand des Web-Projekts GridChargeAtlas V2.
// Aufruf: node tools/build-assets.mjs <pfad-zu-GridChargeAtlas-v2>
import fs from "node:fs";
import path from "node:path";

const src = process.argv[2];
if (!src) { console.error("Aufruf: node tools/build-assets.mjs <pfad-zu-GridChargeAtlas-v2>"); process.exit(1); }
const out = path.join(import.meta.dirname, "..", "app", "src", "main", "assets");
fs.mkdirSync(out, { recursive: true });

const pts = JSON.parse(fs.readFileSync(path.join(src, "public/data/points.json"), "utf8"));
const kreise = JSON.parse(fs.readFileSync(path.join(src, "data/generated/kreise.json"), "utf8"));
const meta = JSON.parse(fs.readFileSync(path.join(src, "data/generated/meta.json"), "utf8"));
const n = pts.n;

// Binärformat (big-endian): "GCA1", n, dann Spalten lat[int×1e5], lon[int×1e5], id[int], kw[u16], op[u16], cls[u8], pts[u8], flags[u8]
const size = 8 + n * (4 + 4 + 4 + 2 + 2 + 1 + 1 + 1);
const buf = Buffer.alloc(size);
let o = 0;
buf.write("GCA1", o, "ascii"); o += 4; buf.writeInt32BE(n, o); o += 4;
for (let i = 0; i < n; i++) { buf.writeInt32BE(Math.round(pts.lat[i] * 1e5), o); o += 4; }
for (let i = 0; i < n; i++) { buf.writeInt32BE(Math.round(pts.lon[i] * 1e5), o); o += 4; }
for (let i = 0; i < n; i++) { buf.writeInt32BE(pts.id[i], o); o += 4; }
for (let i = 0; i < n; i++) { buf.writeUInt16BE(Math.min(65535, pts.kw[i]), o); o += 2; }
for (let i = 0; i < n; i++) { buf.writeUInt16BE(pts.op[i], o); o += 2; }
for (let i = 0; i < n; i++) { buf.writeUInt8(pts.cls[i], o); o += 1; }
for (let i = 0; i < n; i++) { buf.writeUInt8(Math.min(255, pts.pts[i]), o); o += 1; }
for (let i = 0; i < n; i++) { buf.writeUInt8(pts.flags[i], o); o += 1; }
fs.writeFileSync(path.join(out, "stations.bin"), buf);
fs.writeFileSync(path.join(out, "operators.txt"), pts.operators.map((s) => s.replace(/[\r\n]+/g, " ")).join("\n"), "utf8");

const keep = ["ags", "label", "state", "population", "stations", "chargePoints", "installedKw", "ac", "dc", "hpc", "fast", "ultra", "always", "pointsPer100k", "kwPer1000", "inhabitantsPerPoint", "fastPer100k", "topOperators", "centroid"];
fs.writeFileSync(path.join(out, "kreise.json"), JSON.stringify(kreise.map((k) => Object.fromEntries(keep.map((f) => [f, k[f]])))));
const bn = meta.sources.find((s) => s.id === "bnetza");
fs.writeFileSync(path.join(out, "meta.json"), JSON.stringify({
  registerDate: bn.sourceDate, stations: meta.register.stations, chargePoints: meta.register.chargePoints, onMap: n, notOnMap: meta.register.stations - n,
  builtFrom: "GridChargeAtlas V2", generatedAt: meta.generatedAt,
  sources: meta.sources.map((s) => ({ id: s.id, name: s.name, sourceDate: s.sourceDate ?? null, status: s.status, licence: s.licence ?? null, note: s.note ?? null }))
}));
console.log(`stations.bin: ${n} Stationen, ${(size / 1024 / 1024).toFixed(1)} MB; operators: ${pts.operators.length}; kreise: ${kreise.length}`);
