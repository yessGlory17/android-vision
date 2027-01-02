import { readFileSync, readdirSync, statSync } from 'node:fs';

const root = new URL('../app/src/main/assets/minerva_v9/extended/', import.meta.url);
const manifest = JSON.parse(readFileSync(new URL('manifest.json', root), 'utf8'));
const clips = Object.entries(manifest.clips);
if (clips.length !== 10) throw new Error(`Expected 10 clips, found ${clips.length}`);
let frames = 0;
let bytes = 0;
let pages = 0;
for (const [id, clip] of clips) {
  if (!/^rc28_[a-z0-9_]+$/.test(id)) throw new Error(`Invalid clip ID: ${id}`);
  if (!Array.isArray(clip.timing) || clip.timing.length !== clip.source_count ||
      clip.timing.some(ms => !Number.isInteger(ms) || ms < 80 || ms > 5000)) {
    throw new Error(`Invalid timing: ${id}`);
  }
  const expected = Math.ceil(clip.timing.length / 8);
  const dir = new URL(`${id}/`, root);
  const files = readdirSync(dir).sort();
  const names = Array.from({ length: expected }, (_, i) => `${i}.webp`).sort();
  if (JSON.stringify(files) !== JSON.stringify(names)) throw new Error(`Pages mismatch: ${id}`);
  for (const file of files) {
    const path = new URL(file, dir);
    const data = readFileSync(path);
    if (data.toString('ascii', 0, 4) !== 'RIFF' ||
        data.readUInt32LE(4) + 8 !== data.length ||
        data.toString('ascii', 8, 16) !== 'WEBPVP8L' || data[20] !== 0x2f) {
      throw new Error(`Not a complete lossless WebP: ${id}/${file}`);
    }
    const dimensions = data.readUInt32LE(21);
    const width = (dimensions & 0x3fff) + 1;
    const height = ((dimensions >>> 14) & 0x3fff) + 1;
    if (width !== 2560 || height !== 1472) {
      throw new Error(`Unexpected atlas size ${width}x${height}: ${id}/${file}`);
    }
    bytes += statSync(path).size;
    pages++;
  }
  frames += clip.timing.length;
}
if (frames !== 199 || pages !== 25) throw new Error(`Unexpected totals: ${frames} frames, ${pages} pages`);
console.log(`${clips.length} clips, ${frames} frames, ${pages} lossless WebP atlases, ${bytes} bytes`);
