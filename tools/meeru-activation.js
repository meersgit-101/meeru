#!/usr/bin/env node
/**
 * Meeru activation code generator / validator.
 * Mirrors app/src/main/java/com/carlauncher/home/services/Activation.java
 *
 * Code format: MEERU-XXXX-YYYY
 *   XXXX = 4-character seed block (A-Z, 0-9), user-independent
 *   YYYY = 4-hex uppercase checksum: ((sum(block[i] * (i + 3))) * 37 + 0x5A3C) & 0xFFFF
 *
 * Usage:
 *   node tools/meeru-activation.js ALTO            -> MEERU-ALTO-2391
 *   node tools/meeru-activation.js --check CODE    -> exit 0 if valid, 1 if not
 *   node tools/meeru-activation.js --batch 10      -> 10 random codes with seeds
 *   node tools/meeru-activation.js --self-test     -> verify against Java test vectors
 */
'use strict';

const SEED_RE = /^[A-Z0-9]{4}$/;
const CHECK_RE = /^[0-9A-F]{4}$/;

function checksum(block) {
  const b = String(block).toUpperCase();
  let sum = 0;
  for (let i = 0; i < b.length; i++) sum += b.charCodeAt(i) * (i + 3);
  // JS bitwise ops work on signed 32-bit ints; >>> 0 keeps it unsigned, & 0xFFFF gives 16 bits.
  const v = ((sum * 37 + 0x5a3c) & 0xffff) >>> 0;
  return v.toString(16).toUpperCase().padStart(4, '0');
}

function generate(block) {
  const b = String(block).toUpperCase();
  if (!SEED_RE.test(b)) throw new Error('Seed block must be exactly 4 characters A-Z / 0-9');
  return `MEERU-${b}-${checksum(b)}`;
}

function validate(code) {
  if (typeof code !== 'string') return false;
  const c = code.toUpperCase().replace(/ /g, '').replace(/_/g, '-');
  const parts = c.split('-');
  if (parts.length !== 3) return false;
  if (parts[0] !== 'MEERU') return false;
  if (!SEED_RE.test(parts[1])) return false;
  if (!CHECK_RE.test(parts[2])) return false;
  return checksum(parts[1]) === parts[2];
}

function randomSeed() {
  const alphabet = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'; // no 0/O/1/I ambiguity
  let s = '';
  for (let i = 0; i < 4; i++) s += alphabet[Math.floor(Math.random() * alphabet.length)];
  return s;
}

function selfTest() {
  const vectors = [
    ['ALTO', 'MEERU-ALTO-2391'], // produced by Activation.generate("ALTO") in JVM test run
  ];
  let ok = 0;
  for (const [seed, expected] of vectors) {
    const got = generate(seed);
    if (got !== expected) {
      console.error(`FAIL vector ${seed}: expected ${expected}, got ${got}`);
      process.exit(1);
    }
    if (!validate(got)) { console.error(`FAIL validate ${got}`); process.exit(1); }
    ok++;
  }
  // Round-trip a spread of seeds and reject tampered codes.
  for (const seed of ['MEER', 'CIVC', 'PAK1', '2026', 'ABCD', '0000', 'ZZZZ', 'LAHR']) {
    const code = generate(seed);
    if (!validate(code)) { console.error(`FAIL roundtrip ${seed} -> ${code}`); process.exit(1); }
    if (!validate(code.toLowerCase())) { console.error(`FAIL lowercase ${code}`); process.exit(1); }
    if (!validate(' ' + code.replace(/-/g, '_').toLowerCase() + ' ')) { console.error(`FAIL separators ${code}`); process.exit(1); }
    ok++;
  }
  const rejects = [
    '', null, undefined, 'HELLO-WORLD', 'MEERU-ALTO', 'MEERU-ALT-2391', 'MEERU-ALTO-2392',
    'MEERU-ALTO-239', 'MEERU-ALTO-23911', 'MEER1-ALTO-2391', 'MEERU-AL$O-2391', 'MEERU-ALTO-GGGG',
  ];
  for (const bad of rejects) {
    if (validate(bad)) { console.error(`FAIL accepted bad code: ${JSON.stringify(bad)}`); process.exit(1); }
    ok++;
  }
  // Checksum must always be exactly 4 uppercase hex chars over a wide range of blocks.
  const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789';
  for (let i = 0; i < 5000; i++) {
    let s = '';
    for (let k = 0; k < 4; k++) s += alphabet[Math.floor(Math.random() * alphabet.length)];
    const cs = checksum(s);
    if (!/^[0-9A-F]{4}$/.test(cs)) { console.error(`FAIL checksum shape ${s} -> ${cs}`); process.exit(1); }
    if (!validate(generate(s))) { console.error(`FAIL random roundtrip ${s}`); process.exit(1); }
    ok++;
  }
  console.log(`meeru-activation self-test OK (${ok} checks)`);
}

if (require.main === module) {
  const args = process.argv.slice(2);
  if (args.length === 0 || args[0] === '--help' || args[0] === '-h') {
    console.log('Usage: node tools/meeru-activation.js <SEED> | --check <CODE> | --batch <N> | --self-test');
    process.exit(args.length === 0 ? 1 : 0);
  } else if (args[0] === '--self-test') {
    selfTest();
  } else if (args[0] === '--check') {
    const code = args[1];
    const valid = validate(code);
    console.log(`${code || ''} -> ${valid ? 'VALID' : 'INVALID'}`);
    process.exit(valid ? 0 : 1);
  } else if (args[0] === '--batch') {
    const n = Math.max(1, Math.min(1000, parseInt(args[1] || '10', 10) || 10));
    const seen = new Set();
    while (seen.size < n) seen.add(randomSeed());
    for (const seed of seen) console.log(`${generate(seed)}\t(seed ${seed})`);
  } else {
    try {
      const code = generate(args[0]);
      console.log(code);
    } catch (e) {
      console.error('Error: ' + e.message);
      process.exit(1);
    }
  }
}

module.exports = { checksum, generate, validate };
