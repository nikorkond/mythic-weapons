// Generates the weapons' 3D models: Blockbench projects (.bbmodel), Java item models (.json),
// one pixel-art texture per weapon and isometric preview PNGs.
// Usage (from the project root): node tools/gen-models.mjs <outDir>     (outDir "." = this project)
// WARNING: overwrites blockbench/*.bbmodel, the item models and textures — edits made in Blockbench are lost.
//
// Every face of every cuboid gets its own area in the weapon's texture, at D pixels per model unit,
// painted by shade(): a material colour ramp, bevelled face edges, noise and a per-material pattern
// (wood grain, leaf vein, sparks, scratches).
import fs from 'node:fs';
import path from 'node:path';
import { png, hex } from './png.mjs';
import crypto from 'node:crypto';

const out = process.argv[2];
if (!out) throw new Error('outDir required');
const NS = 'mythicweapons';
let D = 2; // texture pixels per model unit (set per weapon from DENSITY)
const DENSITY = {}; // texture pixels per unit per weapon (default 2, like vanilla-sized pixels)
const ROOT_LEAF = [[17.4,18.6,0.7],[18.6,19.8,1.2],[19.8,21.4,1.6],[21.4,23.2,1.8],[23.2,24.8,1.65],[24.8,26.2,1.3],[26.2,27.4,0.95],[27.4,28.4,0.6],[28.4,29.2,0.3]]; // [y0, y1, half-width] of the Rootspear's leaf blade
const GLOW = new Set(['k_blood', 'k_ruby', 's_rune', 's_spark', 'r_rib', 'd_fuller', 'd_gem', 'd_halo', 'd_spark', 'n_core', 'n_edge', 'n_halo', 'v_core', 'v_rim', 'v_halo', 'v_gem', 'e_crystal', 'e_halo', 'e_gem']); // materials rendered full bright // finer pixels for weapons with painted gradients

const mul = (c, f) => c.map((v) => Math.max(0, Math.min(255, Math.round(v * f))));

// ---------- materials: colour ramps, dark -> light ----------
const RAMP = {
  wood: ['#3b2414', '#5a3a1e', '#7d5129', '#a06a35', '#c08a4e'],
  wood_dark: ['#1c120a', '#2e1e10', '#45301b', '#5e4227', '#7a5833'],
  leaf: ['#123318', '#1f5a26', '#2f8433', '#55b443', '#97e266', '#d0f7a0'],
  red: ['#24040a', '#4e0a14', '#83121f', '#b5202b', '#e3443f', '#ff8a78'],
  leather: ['#170c0e', '#2e181b', '#47272b', '#62383d'],
  gold: ['#4a300a', '#875c17', '#c4902c', '#ecc153', '#fff0a8'],
  void: ['#0e0522', '#241050', '#43208f', '#6a3bd0', '#9a6cf2', '#d2b8ff'],
  cyan: ['#0f4249', '#218e95', '#3fd6d2', '#aefcf1'],
  steel: ['#191d26', '#2f3644', '#4a5466', '#6d798e', '#98a4b8', '#d3dbe8'],
  storm: ['#6b4c06', '#b9860f', '#eab92a', '#fff07a'],
  // void edge: black abyss blade with a glowing magenta rim, ash-grey wrapped grip
  abyss: ['#040207', '#08040e', '#0e0718', '#150b24'],
  rim: ['#4a0c3e', '#8c1a70', '#cf34a6', '#f266cf', '#ffb3ea'],
  ash: ['#15171d', '#22262f', '#343a47', '#4b5262', '#677084'],
  // storm hammer: same stone, copper and patina as the Storm Altar
  slate: ['#16191f', '#1d2129', '#2b303b', '#3b4250', '#4e5666', '#646d7e'],
  copper: ['#3e2216', '#5a3220', '#7a4428', '#955634', '#ad6a42', '#c07f55', '#d9a074'],
  patina: ['#163832', '#1f4a43', '#2b5e55', '#3a7468', '#4c8a7c', '#62a090', '#8fd0bd'],
};
// palette names used by the shapes below -> material + base step in its ramp
const MAT = {
  wood_dark: ['wood_dark', 2], wood: ['wood', 2], leaf_dark: ['leaf', 1], leaf: ['leaf', 3],
  red_dark: ['leather', 2], red: ['red', 3], red_light: ['red', 4], gold: ['gold', 2],
  void_dark: ['void', 1], void: ['void', 3], void_light: ['void', 4], cyan: ['cyan', 2],
  steel_dark: ['steel', 1], steel: ['steel', 3], steel_light: ['steel', 4], storm: ['storm', 2],
  abyss: ['abyss', 1], rim: ['rim', 2], rim_dark: ['rim', 1], ash: ['ash', 2],
  slate_dark: ['slate', 1], slate: ['slate', 3], copper: ['copper', 3], copper_dark: ['copper', 2], patina: ['patina', 4],
};

// ---------- weapons: cuboids in model space (y up, built vertically) ----------
// c(name, colour, from, to, rot?) rot = {axis, angle, origin}
const c = (name, color, from, to, rot) => ({ name, color, from, to, rot });
// mirror parts across x = 8 (painters that use x read it back through mx())
const mirrorX = (parts) => parts.map((p) => ({ ...p, mirrored: true, from: [+(16 - p.to[0]).toFixed(3), p.from[1], p.from[2]], to: [+(16 - p.from[0]).toFixed(3), p.to[1], p.to[2]] }));

// ---------- Void Edge variants (VOID_STYLE=dark|longsword|crystal|ring) ----------
// dark: inspired by a dark longsword with a glowing violet fuller (author unknown)
// longsword: inspired by a fan render of a glowing violet longsword (author unknown)
// crystal: inspired by "Enderwalk" (ALISHMII) — glowing violet-to-blue crystal blade, rose-bronze hilt, green gem
// ring: inspired by "VOID" (VIK CLEO NATURIN) — black starry blade with a glowing outline, ring in the hilt
const CRYSTAL_BLADE = [[8.6,10.2,5.8,10],[10.2,11.6,5.3,10],[11.6,13.6,5.7,10],[13.6,14.8,5.2,10],[14.8,17,5.6,10],[17,18.4,5.9,10],[18.4,20.6,5.5,9.9],[20.6,22,6,9.9],[22,24,6.3,9.8],[24,25.4,6.9,9.7],[25.4,26.8,7.5,9.6],[26.8,28,8.2,9.5],[28,29,8.8,9.4],[11,11.6,4.6,5.3],[14.1,14.6,4.5,5.2],[19.2,19.8,4.9,5.5],[23,23.5,5.8,6.3]]; // [y0, y1, x0, x1] // [y0, y1, x0, x1]
const LONG_EDGE = [[6.2,8,5.8,10.2],[8,10,5.85,10.15],[10,12,5.9,10.1],[12,14,5.95,10.05],[14,16,6,10],[16,18,6.08,9.92],[18,20,6.15,9.85],[20,22,6.25,9.75],[22,24,6.4,9.6],[24,25.6,6.6,9.4],[25.6,27,6.8,9.2],[27,28.2,7,9],[28.2,29.2,7.2,8.8],[29.2,30.5,7.4,8.6]]; // glowing edge rects [y0, y1, x0, x1] of the longsword
const DARK_FULLER = [[6.4,11,0.6],[11,16,0.5],[16,21,0.4],[21,24.5,0.25]]; // [y0, y1, half-width] of the dark sword's glowing fuller
const VOID_EDGE = {
  // dark: black longsword, glowing violet fuller, straight cross guard with a violet gem
  dark: [
    c('pommel_end', 'd_steel', [7.5, -5.4, 7.5], [8.5, -5, 8.5]),
    c('pommel', 'd_steel', [7.1, -5, 7.1], [8.9, -3.6, 8.9]),
    c('pommel_gem', 'd_gem', [7.6, -4.6, 7.02], [8.4, -4, 8.98]),
    c('ferrule_low', 'd_bright', [7.35, -3.6, 7.35], [8.65, -3.1, 8.65]),
    c('grip', 'd_grip', [7.5, -3.1, 7.5], [8.5, 1.3, 8.5]),
    c('ferrule_high', 'd_bright', [7.35, 1.3, 7.35], [8.65, 1.8, 8.65]),
    c('guard_center', 'd_steel', [6.5, 1.8, 7.25], [9.5, 4.2, 8.75]),
    c('guard_arm_l', 'd_steel', [3.4, 2.3, 7.4], [6.5, 3.5, 8.6]),
    c('guard_arm_r', 'd_steel', [9.5, 2.3, 7.4], [12.6, 3.5, 8.6]),
    c('guard_thin_l', 'd_steel', [2.4, 2.5, 7.5], [3.4, 3.3, 8.5]),
    c('guard_thin_r', 'd_steel', [12.6, 2.5, 7.5], [13.6, 3.3, 8.5]),
    c('guard_knob_l', 'd_bright', [1.6, 2.1, 7.35], [2.4, 3.7, 8.65]),
    c('guard_knob_r', 'd_bright', [13.6, 2.1, 7.35], [14.4, 3.7, 8.65]),
    c('langet', 'd_steel', [7, 4.2, 7.62], [9, 5.6, 8.38]),
    c('langet_tip', 'd_steel', [7.5, 5.6, 7.62], [8.5, 6.4, 8.38]),
    c('gem', 'd_gem', [7.55, 2.4, 7.15], [8.45, 3.6, 8.85]),
    c('gem_wide', 'd_gem', [7.25, 2.75, 7.18], [8.75, 3.25, 8.82]),
    c('blade_1', 'd_blade', [6.25, 4.2, 7.7], [9.75, 5.4, 8.3]),
    c('blade_2', 'd_blade', [6.5, 5.4, 7.7], [9.5, 26, 8.3]),
    c('blade_3', 'd_blade', [6.7, 26, 7.7], [9.3, 28, 8.3]),
    c('blade_4', 'd_blade', [6.95, 28, 7.7], [9.05, 29.6, 8.3]),
    c('blade_5', 'd_blade', [7.2, 29.6, 7.7], [8.8, 30.8, 8.3]),
    c('blade_6', 'd_blade', [7.45, 30.8, 7.7], [8.55, 31.8, 8.3]),
    c('blade_7', 'd_blade', [7.7, 31.8, 7.7], [8.3, 32.6, 8.3]),
    c('fuller_1', 'd_fuller', [7.4, 6.4, 7.66], [8.6, 11, 8.34]),
    c('fuller_2', 'd_fuller', [7.5, 11, 7.66], [8.5, 16, 8.34]),
    c('fuller_3', 'd_fuller', [7.6, 16, 7.66], [8.4, 21, 8.34]),
    c('fuller_4', 'd_fuller', [7.75, 21, 7.66], [8.25, 24.5, 8.34]),
  ],
  // longsword: glowing pink edge, pale marbled blade, ornate blue crystal guard, grey grip
  longsword: [
    c('pommel_end', 'n_crystal', [7.45, -10, 7.45], [8.55, -9.6, 8.55]),
    c('pommel', 'n_crystal', [7.15, -9.6, 7.15], [8.85, -8.2, 8.85]),
    c('grip', 'n_grip', [7.45, -8.2, 7.45], [8.55, 3.2, 8.55]),
    c('collar', 'n_crystal', [7.2, 3.2, 7.2], [8.8, 3.8, 8.8]),
    c('guard', 'n_crystal', [6.2, 3.6, 7.3], [9.8, 6.4, 8.7]),
    c('guard_wing_l', 'n_crystal', [4.4, 5.2, 7.4], [6.2, 6.4, 8.6]),
    c('guard_wing_r', 'n_crystal', [9.8, 5.2, 7.4], [11.6, 6.4, 8.6]),
    c('guard_horn_l', 'n_crystal', [3.6, 5.4, 7.45], [4.6, 8.2, 8.55]),
    c('guard_horn_r', 'n_crystal', [11.4, 5.4, 7.45], [12.4, 8.2, 8.55]),
    c('guard_curl_l', 'n_crystal', [5, 4, 7.45], [6.2, 5.2, 8.55]),
    c('guard_curl_r', 'n_crystal', [9.8, 4, 7.45], [11, 5.2, 8.55]),
    c('guard_crest', 'n_crystal', [7.1, 6.4, 7.45], [8.9, 7.3, 8.55]),
    c('edge_1', 'n_edge', [5.8, 6.2, 7.82], [10.2, 8, 8.18]),
    c('edge_2', 'n_edge', [5.85, 8, 7.82], [10.15, 10, 8.18]),
    c('edge_3', 'n_edge', [5.9, 10, 7.82], [10.1, 12, 8.18]),
    c('edge_4', 'n_edge', [5.95, 12, 7.82], [10.05, 14, 8.18]),
    c('edge_5', 'n_edge', [6, 14, 7.82], [10, 16, 8.18]),
    c('edge_6', 'n_edge', [6.08, 16, 7.82], [9.92, 18, 8.18]),
    c('edge_7', 'n_edge', [6.15, 18, 7.82], [9.85, 20, 8.18]),
    c('edge_8', 'n_edge', [6.25, 20, 7.82], [9.75, 22, 8.18]),
    c('edge_9', 'n_edge', [6.4, 22, 7.82], [9.6, 24, 8.18]),
    c('edge_10', 'n_edge', [6.6, 24, 7.82], [9.4, 25.6, 8.18]),
    c('edge_11', 'n_edge', [6.8, 25.6, 7.82], [9.2, 27, 8.18]),
    c('edge_12', 'n_edge', [7, 27, 7.82], [9, 28.2, 8.18]),
    c('edge_13', 'n_edge', [7.2, 28.2, 7.82], [8.8, 29.2, 8.18]),
    c('edge_14', 'n_edge', [7.4, 29.2, 7.82], [8.6, 30.5, 8.18]),
    c('blade_1', 'n_core', [6.1, 6.2, 7.72], [9.9, 8, 8.28]),
    c('blade_2', 'n_core', [6.15, 8, 7.72], [9.85, 10, 8.28]),
    c('blade_3', 'n_core', [6.2, 10, 7.72], [9.8, 12, 8.28]),
    c('blade_4', 'n_core', [6.25, 12, 7.72], [9.75, 14, 8.28]),
    c('blade_5', 'n_core', [6.3, 14, 7.72], [9.7, 16, 8.28]),
    c('blade_6', 'n_core', [6.38, 16, 7.72], [9.62, 18, 8.28]),
    c('blade_7', 'n_core', [6.45, 18, 7.72], [9.55, 20, 8.28]),
    c('blade_8', 'n_core', [6.55, 20, 7.72], [9.45, 22, 8.28]),
    c('blade_9', 'n_core', [6.7, 22, 7.72], [9.3, 24, 8.28]),
    c('blade_10', 'n_core', [6.9, 24, 7.72], [9.1, 25.6, 8.28]),
    c('blade_11', 'n_core', [7.1, 25.6, 7.72], [8.9, 27, 8.28]),
    c('blade_12', 'n_core', [7.3, 27, 7.72], [8.7, 28.2, 8.28]),
    c('blade_13', 'n_core', [7.5, 28.2, 7.72], [8.5, 29.2, 8.28]),
    c('blade_14', 'n_core', [7.7, 29.2, 7.72], [8.3, 30, 8.28]),
    c('halo', 'n_halo', [3.2, 6.2, 7.995], [12.8, 32, 8.005]), // translucent glow in the blade's plane
  ],
  ring: [
    // long thin grip, no pommel
    c('grip', 'v_grip', [7.6, -10, 7.6], [8.4, 2.2, 8.4]),
    c('grip_cap', 'v_metal', [7.5, -10.4, 7.5], [8.5, -10, 8.5]),
    // ribs under the ring, longer to the right
    c('rib_1', 'v_metal', [7.2, 0.2, 7.65], [10.2, 0.55, 8.35]),
    c('rib_2', 'v_metal', [6.9, 0.95, 7.65], [10.9, 1.3, 8.35]),
    c('rib_3', 'v_metal', [6.6, 1.7, 7.65], [10.4, 2.05, 8.35]),
    // round ring (stepped corners)
    c('ring_bottom', 'v_metal', [7.3, 2.2, 7.6], [8.7, 2.65, 8.4]),
    c('ring_top', 'v_metal', [7.3, 5.85, 7.6], [8.7, 6.3, 8.4]),
    c('ring_left', 'v_metal', [6.1, 3.4, 7.6], [6.55, 5.1, 8.4]),
    c('ring_right', 'v_metal', [9.45, 3.4, 7.6], [9.9, 5.1, 8.4]),
    c('ring_bl', 'v_metal', [6.55, 2.65, 7.6], [7.3, 3.4, 8.4]),
    c('ring_br', 'v_metal', [8.7, 2.65, 7.6], [9.45, 3.4, 8.4]),
    c('ring_tl', 'v_metal', [6.55, 5.1, 7.6], [7.3, 5.85, 8.4]),
    c('ring_tr', 'v_metal', [8.7, 5.1, 7.6], [9.45, 5.85, 8.4]),
    c('spur_left', 'v_metal', [4.9, 4.5, 7.7], [6.1, 4.85, 8.3]),
    c('spur_right', 'v_metal', [9.9, 3, 7.7], [11.3, 3.35, 8.3]),
    // throat under the blade: crescent notch on the right, jagged teeth on the left
    c('throat', 'v_metal', [6.6, 6.3, 7.62], [8.4, 9.6, 8.38]),
    c('throat_r_low', 'v_metal', [8.4, 6.3, 7.62], [9.4, 7.3, 8.38]),
    c('throat_r_high', 'v_metal', [8.4, 8.7, 7.62], [9.4, 9.6, 8.38]),
    c('notch_lip', 'v_rim', [8.4, 7.3, 7.66], [8.6, 8.7, 8.34]),
    c('tooth_1', 'v_metal', [5.4, 6.6, 7.7], [6.6, 6.95, 8.3]),
    c('tooth_2', 'v_metal', [5.8, 7.5, 7.7], [6.6, 7.85, 8.3]),
    c('tooth_3', 'v_metal', [5.2, 8.4, 7.7], [6.6, 8.75, 8.3]),
    c('tooth_4', 'v_metal', [5.9, 9.2, 7.7], [6.6, 9.5, 8.3]),
    // tall narrow blade, flat tip
    c('blade_rim', 'v_rim', [6.5, 9.6, 7.8], [9.5, 26.25, 8.2]),
    c('halo', 'v_halo', [3.5, 9, 7.995], [11, 28.5, 8.005]), // translucent glow in the blade's plane, stronger on the left
    c('blade', 'v_core', [6.75, 9.6, 7.7], [9.25, 26, 8.3]),
  ],
  crystal: [
    c('pommel_gem', 'e_gem', [7.55, -6.4, 7.55], [8.45, -5.6, 8.45]),
    c('pommel', 'e_bronze', [7.25, -5.6, 7.25], [8.75, -3.3, 8.75]),
    c('pommel_gem_front', 'e_gem', [7.7, -5.3, 7.15], [8.3, -4.5, 8.85]),
    c('ball', 'e_bronze', [7, -3.1, 7], [9, -1.8, 9]),
    c('ball_round', 'e_bronze', [7.25, -3.4, 7.25], [8.75, -1.5, 8.75]),
    c('grip', 'e_leather', [7.4, -1.5, 7.4], [8.6, 4.6, 8.6]),
    c('guard', 'e_bronze', [5.2, 4.6, 7], [10.8, 7.8, 9]),
    c('guard_plate', 'e_bronze', [5.8, 7.8, 7.3], [10.4, 8.6, 8.7]),
    c('arm_left', 'e_bronze', [2.4, 5.6, 7.5], [5.2, 6.5, 8.5]),
    c('arm_right', 'e_bronze', [10.8, 5.6, 7.5], [13.6, 6.5, 8.5]),
    c('arm_tip_left', 'e_bronze', [1.2, 5, 7.45], [2.4, 7, 8.55]),
    c('arm_tip_right', 'e_bronze', [13.6, 5, 7.45], [14.8, 7, 8.55]),
    c('arm_hook_left', 'e_bronze', [1.2, 4.2, 7.5], [1.9, 5, 8.5]),
    c('arm_hook_right', 'e_bronze', [14.1, 4.2, 7.5], [14.8, 5, 8.5]),
    c('blade_1', 'e_crystal', [5.8, 8.6, 7.7], [10, 10.2, 8.3]),
    c('blade_2', 'e_crystal', [5.3, 10.2, 7.7], [10, 11.6, 8.3]),
    c('blade_3', 'e_crystal', [5.7, 11.6, 7.7], [10, 13.6, 8.3]),
    c('blade_4', 'e_crystal', [5.2, 13.6, 7.7], [10, 14.8, 8.3]),
    c('blade_5', 'e_crystal', [5.6, 14.8, 7.7], [10, 17, 8.3]),
    c('blade_6', 'e_crystal', [5.9, 17, 7.7], [10, 18.4, 8.3]),
    c('blade_7', 'e_crystal', [5.5, 18.4, 7.7], [9.9, 20.6, 8.3]),
    c('blade_8', 'e_crystal', [6, 20.6, 7.7], [9.9, 22, 8.3]),
    c('blade_9', 'e_crystal', [6.3, 22, 7.7], [9.8, 24, 8.3]),
    c('blade_10', 'e_crystal', [6.9, 24, 7.7], [9.7, 25.4, 8.3]),
    c('blade_11', 'e_crystal', [7.5, 25.4, 7.7], [9.6, 26.8, 8.3]),
    c('blade_12', 'e_crystal', [8.2, 26.8, 7.7], [9.5, 28, 8.3]),
    c('blade_13', 'e_crystal', [8.8, 28, 7.7], [9.4, 29, 8.3]),
    c('shard_1', 'e_crystal', [4.6, 11, 7.78], [5.3, 11.6, 8.22]),
    c('shard_2', 'e_crystal', [4.5, 14.1, 7.78], [5.2, 14.6, 8.22]),
    c('shard_3', 'e_crystal', [4.9, 19.2, 7.78], [5.5, 19.8, 8.22]),
    c('shard_4', 'e_crystal', [5.8, 23, 7.78], [6.3, 23.5, 8.22]),
    c('spine', 'e_crystal', [7, 8.6, 7.6], [8.2, 23, 8.4]),
    c('edge_low', 'e_bronze', [10, 8.6, 7.82], [10.3, 18.4, 8.18]),
    c('edge_high', 'e_bronze', [9.9, 18.4, 7.82], [10.2, 22, 8.18]),
    c('halo', 'e_halo', [2.5, 8.6, 7.995], [13, 31, 8.005]), // translucent glow in the blade's plane
  ],
};

const W = {
  // Rootspear: living-leaf blade on a crown of roots, bark shaft with a climbing vine, root tangle at the butt
  rootspear: [
    c('root_knot', 'r_bark', [7.1, -9.2, 7.1], [8.9, -7.8, 8.9]),
    c('root_tip', 'r_root', [7.5, -10.2, 7.5], [8.5, -9.2, 8.5]),
    c('root_tip2', 'r_root', [7.75, -10.8, 7.75], [8.25, -10.2, 8.25]),
    c('root_left', 'r_root', [6.3, -9, 7.6], [7.1, -8.4, 8.4]),
    c('root_left_down', 'r_root', [6.3, -9.8, 7.6], [6.8, -9, 8.1]),
    c('root_right', 'r_root', [8.9, -8.6, 7.7], [9.6, -8.1, 8.3]),
    c('root_back', 'r_root', [7.7, -9, 8.9], [8.3, -8.5, 9.6]),
    c('shaft', 'r_bark', [7.5, -7.8, 7.5], [8.5, 16, 8.5]),
    c('knot_1', 'r_bark', [8.5, -4, 7.8], [8.8, -3.2, 8.3]),
    c('knot_2', 'r_bark', [7.2, 9, 7.7], [7.5, 9.8, 8.2]),
    c('grip_low', 'r_moss', [7.2, 0.5, 7.2], [8.8, 1, 8.8]),
    c('grip', 'r_root', [7.3, 1, 7.3], [8.7, 5.5, 8.7]),
    c('grip_high', 'r_moss', [7.2, 5.5, 7.2], [8.8, 6, 8.8]),
    c('vine_low_1', 'r_moss', [7.6, -6, 8.5], [8.4, -5.2, 8.8]),
    c('vine_low_2', 'r_moss', [8.5, -4.8, 7.6], [8.8, -4, 8.4]),
    c('vine_low_3', 'r_moss', [7.6, -3.6, 7.2], [8.4, -2.8, 7.5]),
    c('vine_low_4', 'r_moss', [7.2, -2.4, 7.6], [7.5, -1.6, 8.4]),
    c('vine_1', 'r_moss', [7.6, 7, 8.5], [8.4, 7.8, 8.8]),
    c('vine_2', 'r_moss', [8.5, 8.2, 7.6], [8.8, 9, 8.4]),
    c('vine_3', 'r_moss', [7.6, 9.4, 7.2], [8.4, 10.2, 7.5]),
    c('vine_4', 'r_moss', [7.2, 10.6, 7.6], [7.5, 11.4, 8.4]),
    c('vine_5', 'r_moss', [7.6, 11.8, 8.5], [8.4, 12.6, 8.8]),
    c('vine_6', 'r_moss', [8.5, 13, 7.6], [8.8, 13.8, 8.4]),
    c('vine_7', 'r_moss', [7.6, 14.2, 7.2], [8.4, 15, 7.5]),
    c('vine_leaf_1', 'r_leaf', [8.8, 8.4, 7.9], [9.9, 8.8, 8.1]),
    c('vine_leaf_2', 'r_leaf', [6.1, 10.8, 7.9], [7.2, 11.2, 8.1]),
    c('vine_leaf_3', 'r_leaf', [8.8, 13.2, 7.9], [9.9, 13.6, 8.1]),
    c('vine_leaf_4', 'r_leaf', [6.1, -2.2, 7.9], [7.2, -1.8, 8.1]),
    c('socket', 'r_bark', [7, 16, 7], [9, 17.4, 9]),
    c('moss_crown', 'r_moss', [6.8, 17.2, 6.8], [9.2, 17.6, 9.2]),
    c('prong_left', 'r_root', [6.3, 16.4, 7.6], [7, 18.8, 8.4]),
    c('prong_right', 'r_root', [9, 16.4, 7.6], [9.7, 18.8, 8.4]),
    c('prong_left_foot', 'r_root', [5.7, 16, 7.7], [6.3, 16.8, 8.3]),
    c('prong_right_foot', 'r_root', [9.7, 16, 7.7], [10.3, 16.8, 8.3]),
    c('prong_front', 'r_root', [7.6, 16.4, 9], [8.4, 18, 9.5]),
    c('prong_back', 'r_root', [7.6, 16.4, 6.5], [8.4, 18, 7]),
    c('flower', 'r_flower', [9, 17.5, 8.6], [9.5, 18, 9.1]),
    c('leaf_1', 'r_blade', [7.3, 17.4, 7.75], [8.7, 18.6, 8.25]),
    c('leaf_2', 'r_blade', [6.8, 18.6, 7.75], [9.2, 19.8, 8.25]),
    c('leaf_3', 'r_blade', [6.4, 19.8, 7.75], [9.6, 21.4, 8.25]),
    c('leaf_4', 'r_blade', [6.2, 21.4, 7.75], [9.8, 23.2, 8.25]),
    c('leaf_5', 'r_blade', [6.35, 23.2, 7.75], [9.65, 24.8, 8.25]),
    c('leaf_6', 'r_blade', [6.7, 24.8, 7.75], [9.3, 26.2, 8.25]),
    c('leaf_7', 'r_blade', [7.05, 26.2, 7.75], [8.95, 27.4, 8.25]),
    c('leaf_8', 'r_blade', [7.4, 27.4, 7.75], [8.6, 28.4, 8.25]),
    c('leaf_9', 'r_blade', [7.7, 28.4, 7.75], [8.3, 29.2, 8.25]),
    c('midrib', 'r_rib', [7.75, 17.4, 7.65], [8.25, 28.4, 8.35]),
  ],
  // Crimson Cleaver: crimson slab blade with a bright edge, blackstone-and-gold spine, glowing blood groove,
  // cleaver hole in a gold ring, gold hilt with rubies
  crimson_cleaver: mirrorX([
    c('pommel', 'k_gold', [7.1, -8, 7.1], [8.9, -6.6, 8.9]),
    c('pommel_end', 'k_gold', [7.5, -8.4, 7.5], [8.5, -8, 8.5]),
    c('pommel_ruby', 'k_ruby', [7.6, -7.6, 7.02], [8.4, -7, 8.98]),
    c('grip_ring_low', 'k_gold', [7.3, -6.6, 7.3], [8.7, -6.1, 8.7]),
    c('grip', 'k_leather', [7.45, -6.1, 7.45], [8.55, 1.9, 8.55]),
    c('grip_ring_high', 'k_gold', [7.3, 1.9, 7.3], [8.7, 2.4, 8.7]),
    c('guard', 'k_stone', [5, 2.4, 7.2], [11, 3.6, 8.8]),
    c('guard_cap_l', 'k_gold', [4.4, 2.2, 7.1], [5, 3.8, 8.9]),
    c('guard_cap_r', 'k_gold', [11, 2.2, 7.1], [11.6, 3.8, 8.9]),
    c('guard_boss', 'k_gold', [7.1, 2.1, 7.05], [8.9, 3.9, 8.95]),
    c('guard_ruby', 'k_ruby', [7.6, 2.6, 6.98], [8.4, 3.4, 9.02]),
    c('blade_1', 'k_blade', [5.6, 3.6, 7.7], [11, 5.2, 8.3]),
    c('blade_2', 'k_blade', [5.6, 5.2, 7.7], [12.6, 19.5, 8.3]),
    c('blade_3', 'k_blade', [5.6, 19.5, 7.7], [12.2, 20.7, 8.3]),
    c('blade_4', 'k_blade', [5.6, 20.7, 7.7], [11.4, 21.6, 8.3]),
    c('edge_1', 'k_edge', [11, 3.8, 7.78], [11.4, 5.2, 8.22]),
    c('edge_2', 'k_edge', [12.6, 5.2, 7.78], [13.2, 19.5, 8.22]),
    c('edge_3', 'k_edge', [12.2, 19.5, 7.78], [12.8, 20.7, 8.22]),
    c('edge_4', 'k_edge', [11.4, 20.7, 7.78], [12, 21.6, 8.22]),
    c('spine', 'k_stone', [5, 3.6, 7.55], [5.6, 21.6, 8.45]),
    c('spine_cap', 'k_gold', [5, 21.6, 7.55], [7, 22.1, 8.45]),
    c('blood_groove', 'k_blood', [6.9, 5, 7.66], [7.5, 17.6, 8.34]),
    c('hole_rim', 'k_gold', [6.4, 18.2, 7.66], [8.2, 20, 8.34]),
    c('hole', 'k_hole', [6.8, 18.6, 7.62], [7.8, 19.6, 8.38]),
  ]),
  void_edge: VOID_EDGE[process.env.VOID_STYLE || 'dark'],
  // Storm Hammer: copper head with slate striking faces, glowing patina rune with a bolt, lightning rod on top
  storm_hammer: [
    c('pommel', 's_slate', [7.1, -10, 7.1], [8.9, -8.6, 8.9]),
    c('pommel_ring', 's_copper', [7.3, -8.6, 7.3], [8.7, -8.2, 8.7]),
    c('pommel_gem', 's_rune', [7.6, -9.6, 7.02], [8.4, -9, 8.98]),
    c('handle', 's_wood', [7.45, -8.2, 7.45], [8.55, 10, 8.55]),
    c('grip', 's_leather', [7.35, -7.6, 7.35], [8.65, -1.4, 8.65]),
    c('ring_1', 's_copper', [7.3, -1.4, 7.3], [8.7, -0.9, 8.7]),
    c('ring_2', 's_copper', [7.3, 3.6, 7.3], [8.7, 4.1, 8.7]),
    c('ring_3', 's_copper', [7.3, 7.4, 7.3], [8.7, 7.9, 8.7]),
    c('collar', 's_copper', [7.1, 9.6, 7.1], [8.9, 12, 8.9]),
    c('collar_lip', 's_slate', [6.8, 11.4, 6.8], [9.2, 12, 9.2]),
    c('head', 's_copper', [3.2, 12, 4.5], [12.8, 19, 11.5]),
    c('band_left', 's_slate', [4, 11.7, 4.2], [4.9, 19.3, 11.8]),
    c('band_right', 's_slate', [11.1, 11.7, 4.2], [12, 19.3, 11.8]),
    c('face_left', 's_slate', [2.4, 12, 4.5], [3.2, 19, 11.5]),
    c('face_right', 's_slate', [12.8, 12, 4.5], [13.6, 19, 11.5]),
    c('rune_front', 's_rune', [6, 13, 4.3], [10, 18, 4.5]),
    c('rune_back', 's_rune', [6, 13, 11.5], [10, 18, 11.7]),
    c('rivet_f1', 's_rivet', [5.4, 13.2, 4.25], [5.9, 13.7, 4.5]),
    c('rivet_b1', 's_rivet', [5.4, 13.2, 11.5], [5.9, 13.7, 11.75]),
    c('rivet_f2', 's_rivet', [5.4, 17.3, 4.25], [5.9, 17.8, 4.5]),
    c('rivet_b2', 's_rivet', [5.4, 17.3, 11.5], [5.9, 17.8, 11.75]),
    c('rivet_f3', 's_rivet', [10.1, 13.2, 4.25], [10.6, 13.7, 4.5]),
    c('rivet_b3', 's_rivet', [10.1, 13.2, 11.5], [10.6, 13.7, 11.75]),
    c('rivet_f4', 's_rivet', [10.1, 17.3, 4.25], [10.6, 17.8, 4.5]),
    c('rivet_b4', 's_rivet', [10.1, 17.3, 11.5], [10.6, 17.8, 11.75]),
    c('rod_base', 's_copper', [7, 19, 7], [9, 19.8, 9]),
    c('rod', 's_copper', [7.6, 19.8, 7.6], [8.4, 22.4, 8.4]),
    c('rod_tip', 's_spark', [7.75, 22.4, 7.75], [8.25, 23.2, 8.25]),
  ],
};

const DISPLAY = {
  thirdperson_righthand: { rotation: [0, -90, 0], translation: [0, 4, 0.5], scale: [0.85, 0.85, 0.85] },
  thirdperson_lefthand: { rotation: [0, 90, 0], translation: [0, 4, 0.5], scale: [0.85, 0.85, 0.85] },
  firstperson_righthand: { rotation: [0, -90, 25], translation: [1.13, 3.2, 1.13], scale: [0.68, 0.68, 0.68] },
  firstperson_lefthand: { rotation: [0, 90, -25], translation: [1.13, 3.2, 1.13], scale: [0.68, 0.68, 0.68] },
  ground: { rotation: [0, 0, 0], translation: [0, 12, 0], scale: [0.85, 0.85, 0.85] }, // same size as in hand, lifted so it doesn't sink into the floor
  gui: { rotation: [0, 0, -45], translation: [-1, -1, 0], scale: [0.48, 0.48, 0.48] },
  fixed: { rotation: [0, 0, -45], translation: [0, 0, 0], scale: [0.6, 0.6, 0.6] },
};
const FACES = ['north', 'east', 'south', 'west', 'up', 'down'];

// ---------- faces: origin = texture's top-left corner, u = texture right, v = texture down (Minecraft UV convention) ----------
function faceGeom(p, f) {
  const [ax, ay, az] = p.from, [bx, by, bz] = p.to, dx = bx - ax, dy = by - ay, dz = bz - az;
  return {
    north: { o: [bx, by, az], u: [-dx, 0, 0], v: [0, -dy, 0] },
    south: { o: [ax, by, bz], u: [dx, 0, 0], v: [0, -dy, 0] },
    east: { o: [bx, by, bz], u: [0, 0, -dz], v: [0, -dy, 0] },
    west: { o: [ax, by, az], u: [0, 0, dz], v: [0, -dy, 0] },
    up: { o: [ax, by, az], u: [dx, 0, 0], v: [0, 0, dz] },
    down: { o: [ax, ay, bz], u: [dx, 0, 0], v: [0, 0, -dz] },
  }[f];
}
const len = (v) => Math.hypot(...v);
const px = (units) => Math.max(1, Math.round(units * D));

// ---------- painting ----------
function hash(...n) {
  let h = 2166136261;
  for (const v of n) { h ^= Math.round(v * 64) | 0; h = Math.imul(h, 16777619); h ^= h >>> 13; }
  return ((h >>> 0) % 10007) / 10007;
}
/** Colour of one texture pixel. part: the cuboid; g: face geometry; (i, j): pixel in a w x h face. */
// ---------- Void Edge: painted with smooth colour mixes instead of ramps ----------
const mix = (a, b, t) => a.map((v, k) => Math.round(v + (b[k] - v) * Math.max(0, Math.min(1, t))));
function vnoise(x, y, seed) { // smooth value noise
  const x0 = Math.floor(x), y0 = Math.floor(y), fx = x - x0, fy = y - y0;
  const sx = fx * fx * (3 - 2 * fx), sy = fy * fy * (3 - 2 * fy);
  const v = (a, b) => hash(a, b, seed);
  return (v(x0, y0) * (1 - sx) + v(x0 + 1, y0) * sx) * (1 - sy) + (v(x0, y0 + 1) * (1 - sx) + v(x0 + 1, y0 + 1) * sx) * sy;
}
const V = {
  black: hex('#020104'), deep: hex('#0b0419'), violet: hex('#35115f'), blue: hex('#1f2a8a'),
  magenta: hex('#9a2280'), pink: hex('#cf46a8'), white: hex('#eeb0dc'),
  metal0: hex('#0c0610'), metal1: hex('#24112c'), metal2: hex('#40203f'),
  ash0: hex('#111419'), ash1: hex('#1d232b'), ash2: hex('#2f3843'), ash3: hex('#485664'),
};
function voidPaint(part, g, i, j, w, h, pos) {
  const edge = Math.min(i, j, w - 1 - i, h - 1 - j); // pixels from the face border
  const broad = g.u[2] === 0 && g.v[2] === 0; // front/back face
  const n = hash(Math.floor(pos[0] * D), Math.floor(pos[1] * D), Math.floor(pos[2] * D), 21);
  if (part.color === 'v_core') {
    if (!broad) return mix(V.magenta, V.pink, 0.4 + 0.4 * n);
    const x = pos[0], y = pos[1];
    // nebula: violet and blue clouds, thicker towards the tip and the left (spine) side
    const k = (y - 9.6) / 16.4, side = (9.25 - x) / 2.5;
    const cloud = vnoise(x * 1.3, y * 0.7, 31) * 0.6 + vnoise(x * 3, y * 1.6, 32) * 0.4;
    let col = mix(V.black, V.deep, 0.5 + 0.5 * vnoise(x * 0.8, y * 0.5, 33));
    col = mix(col, V.violet, Math.max(0, cloud - 0.45) * 2.2 * (0.35 + 0.65 * k) * (0.5 + 0.5 * side));
    col = mix(col, V.blue, Math.max(0, vnoise(x * 2, y * 1.1, 34) - 0.62) * 2.5 * k);
    // stars
    if (n > 0.985) return V.white;
    if (n > 0.972) return mix(V.pink, V.blue, hash(i, j, 22));
    // inner glow along the border
    if (edge === 0) return mix(V.magenta, V.pink, 0.6);
    if (edge === 1) return mix(col, V.violet, 0.45);
    if (edge === 2) return mix(col, V.violet, 0.15);
    return col;
  }
  if (part.color === 'v_rim') { // thin bright edge line
    const shimmer = 0.5 + 0.5 * Math.sin(pos[1] * 2.3 + pos[0]);
    if (part.name === 'notch_lip') return mix(V.magenta, V.pink, 0.5);
    const bright = (pos[0] < 8 || pos[1] > 26) ? 1 : 0.55;
    return mix(V.magenta, mix(V.pink, V.white, 0.25 + 0.5 * shimmer), bright + (n - 0.5) * 0.15);
  }
  if (part.color === 'v_halo') { // soft glow around the blade, fading outwards, with sparks
    if (!broad) return [0, 0, 0, 0];
    const x = pos[0], y = pos[1];
    const dx = Math.max(6.5 - x, 0, x - 9.5), dy = Math.max(9.6 - y, 0, y - 26.25);
    const d = Math.hypot(dx, dy);
    if (d === 0 || y < 9.6) return [0, 0, 0, 0];
    const left = x < 8 ? 1 : 0.45; // the glow drifts off the left edge and the tip
    const up = 0.5 + 0.5 * (y - 9.6) / 16.65;
    const cloud = (0.45 + 0.55 * vnoise(x * 1.2, y * 0.6, 41)) * up * left;
    const a = Math.min(1, cloud * 1.5) * Math.exp(-d * (x < 8 ? 1.05 : 1.9));
    if (n > 0.985 && d < 2.2 && x < 8) return [...mix(V.pink, V.white, 0.4), 190]; // drifting sparks
    if (a < 0.05) return [0, 0, 0, 0];
    const far = Math.min(1, d / 2.2);
    const col = far < 0.5 ? mix(V.pink, V.magenta, far * 2) : mix(V.magenta, mix(V.violet, V.blue, 0.5), (far - 0.5) * 2);
    return [...col, Math.round(a * 165)];
  }
  if (part.color === 'v_gem') return mix(V.pink, V.white, edge === 0 ? 0.1 : 0.55);
  if (part.color === 'v_metal') {
    // dark purple metal; the far end of each claw (away from the blade axis) glows
    const span = Math.max(Math.abs(part.from[0] - 8), Math.abs(part.to[0] - 8));
    const tip = span > 2 ? Math.max(0, (Math.abs(pos[0] - 8) - 1.5) / (span - 1.5)) : 0;
    if (w < 3 || h < 3) { // thin bars: dark magenta metal catching the blade's glow
      const lit = g.v[1] === 0 ? 0.55 : 0.3; // top/bottom faces a bit brighter
      return mix(mix(V.metal1, V.metal2, 0.5 + n * 0.5), V.magenta, lit * (0.6 + 0.4 * n));
    }
    let col = mix(V.metal1, V.metal2, n * 0.6 + (edge === 0 ? 0.5 : 0));
    if (h >= 3 && w >= 3 && edge === 0 && j === 0) col = mix(col, V.magenta, 0.45); // lit upper edge
    if (tip > 0.7) col = mix(col, V.magenta, tip * 0.5); // faintly glowing tip
    if (n < 0.08) col = mix(col, V.metal0, 0.5);
    return col;
  }
  if (part.color === 'v_grip') {
    // spiral wrap: diagonal bands around the grip, a faint violet tint near the guard
    const around = pos[0] + pos[2];
    const band = ((Math.floor((pos[1] + around * 0.6) * D * 0.9) % 3) + 3) % 3;
    let col = [V.ash1, V.ash2, V.ash0][band];
    if (band === 1 && n > 0.75) col = V.ash3; // worn highlight on the wrap
    return col;
  }
  return null;
}

const E = {
  lav: hex('#c48cff'), violet: hex('#8a35ee'), indigo: hex('#4b2fd2'), blue: hex('#2627a0'), white: hex('#f4eaff'),
  b0: hex('#3a221b'), b1: hex('#6e4636'), b2: hex('#9c6c56'), b3: hex('#c8977f'), b4: hex('#ecc3ad'),
  l0: hex('#1e130f'), l1: hex('#352219'), l2: hex('#4f3426'),
  g0: hex('#2f8a3c'), g1: hex('#7cf07a'),
};
function crystalAt(x, y, n, sideEdge) { // violet near the hilt, deep blue at the tip, vertical fracture streaks
  const t = Math.max(0, Math.min(1, (y - 8.6) / 20.4));
  let col = t < 0.35 ? mix(E.lav, E.violet, t / 0.35) : t < 0.7 ? mix(E.violet, E.indigo, (t - 0.35) / 0.35) : mix(E.indigo, E.blue, (t - 0.7) / 0.3);
  const streak = vnoise(x * 3.2, y * 0.3, 51) - 0.5;
  col = streak > 0 ? mix(col, E.white, streak * 0.5 * (1 - t * 0.6)) : mix(col, E.blue, -streak * 0.6);
  if (x > 9.3) col = mix(col, E.blue, 0.45); // darker along the straight edge
  if (sideEdge && x < 9) col = mix(col, E.white, 0.3); // lit jagged edge
  if (n > 0.992) col = E.white; // glints
  return col;
}
function enderPaint(part, g, i, j, w, h, pos) {
  const edge = Math.min(i, j, w - 1 - i, h - 1 - j);
  const broad = g.u[2] === 0 && g.v[2] === 0;
  const n = hash(Math.floor(pos[0] * D), Math.floor(pos[1] * D), Math.floor(pos[2] * D), 23);
  const [x, y] = pos;
  if (part.color === 'e_crystal') {
    // only the outer (left/right) border is lit, so stacked segments don't show seams
    let col = crystalAt(x, y, n, broad && (i === 0 || i === w - 1) && part.name !== 'spine');
    if (part.name === 'spine') col = mix(col, E.white, 0.12);

    return col;
  }
  if (part.color === 'e_halo') {
    if (!broad) return [0, 0, 0, 0];
    let d = Infinity, inside = false;
    for (const [y0, y1, x0, x1] of CRYSTAL_BLADE) {
      const dx = Math.max(x0 - x, 0, x - x1), dy = Math.max(y0 - y, 0, y - y1);
      if (dx === 0 && dy === 0) inside = true;
      d = Math.min(d, Math.hypot(dx, dy));
    }
    if (inside || y < 8.6) return [0, 0, 0, 0];
    const t = Math.max(0, Math.min(1, (y - 8.6) / 20.4));
    const a = (0.5 + 0.5 * vnoise(x * 1.1, y * 0.5, 52)) * Math.exp(-d * 1.4);
    if (n > 0.996 && d < 2.5) return [...E.white, 210]; // stars
    if (a < 0.05) return [0, 0, 0, 0];
    return [...mix(t < 0.5 ? E.violet : E.indigo, E.blue, Math.min(1, d / 2)), Math.round(a * 150)];
  }
  if (part.color === 'e_gem') return mix(E.g0, E.g1, edge === 0 ? 0.2 : 0.5 + 0.5 * n);
  if (part.color === 'e_leather') { // dark wrap with raised bands
    const band = ((Math.floor(y * D) % 5) + 5) % 5;
    return band === 0 ? E.l0 : band === 4 ? E.l2 : mix(E.l1, E.l2, n * 0.5);
  }
  if (part.color === 'e_bronze') { // rose bronze, bevelled, with carved grooves on big faces
    let col = mix(E.b2, E.b3, 0.3 + n * 0.3);
    if (w >= 3 && h >= 3) {
      if (j === 0 || i === 0) col = E.b4;
      else if (j === h - 1 || i === w - 1) col = E.b1;
      else if (w >= 8 && h >= 6 && (i === 2 || i === w - 3 || j === 2 || j === h - 3)) col = E.b1; // carved inner frame
    }
    return col;
  }
  return null;
}

const N = {
  m0: hex('#a59cd6'), m1: hex('#d2cbf3'), m2: hex('#f1edff'), m3: hex('#ffffff'),
  pink: hex('#ff86e4'), hot: hex('#ffd2f6'), mag: hex('#b84bdc'), haze: hex('#6d4cf0'), deep: hex('#3b2fb8'),
  c0: hex('#1b1a6e'), c1: hex('#2f2fa8'), c2: hex('#4747d6'), c3: hex('#7c7cf4'), c4: hex('#b5b5ff'),
  g0: hex('#26282f'), g1: hex('#3a3d48'), g2: hex('#565a69'), g3: hex('#767b8c'),
};
function longPaint(part, g, i, j, w, h, pos) {
  const edge = Math.min(i, j, w - 1 - i, h - 1 - j);
  const broad = g.u[2] === 0 && g.v[2] === 0;
  const n = hash(Math.floor(pos[0] * D), Math.floor(pos[1] * D), Math.floor(pos[2] * D), 25);
  const [x, y] = pos;
  if (part.color === 'n_core') { // pale marble with soft lavender veins, slight glow near the edges
    const v = vnoise(x * 0.9, y * 0.3, 61) * 0.75 + vnoise(x * 2.2, y * 0.8, 62) * 0.25;
    let col = mix(N.m1, N.m2, v);
    if (Math.abs(v - 0.5) < 0.02) col = mix(col, N.m0, 0.6); // faint vein
    if (n > 0.97) col = N.m3; // sheen
    if (broad && (i === 0 || i === w - 1)) col = mix(col, N.pink, 0.45); // inner glow
    else if (broad && (i === 1 || i === w - 2)) col = mix(col, N.pink, 0.15);
    return col;
  }
  if (part.color === 'n_edge') { // glowing pink rim
    return mix(N.pink, N.hot, (broad ? 0.25 : 0.5) + (n - 0.5) * 0.2);
  }
  if (part.color === 'n_halo') {
    if (!broad) return [0, 0, 0, 0];
    let d = Infinity, inside = false;
    for (const [y0, y1, x0, x1] of LONG_EDGE) {
      const dx = Math.max(x0 - x, 0, x - x1), dy = Math.max(y0 - y, 0, y - y1);
      if (dx === 0 && dy === 0) inside = true;
      d = Math.min(d, Math.hypot(dx, dy));
    }
    if (inside || y < 6.2) return [0, 0, 0, 0];
    const a = Math.exp(-d * 1.25) * (0.85 + 0.15 * vnoise(x, y * 0.5, 63));
    if (a < 0.05) return [0, 0, 0, 0];
    return [...mix(N.mag, N.haze, Math.min(1, d / 1.2)), Math.round(a * 170)];
  }
  if (part.color === 'n_crystal') { // blue crystal guard with glowing pink curls
    let col = mix(N.c1, N.c2, 0.3 + 0.5 * vnoise(x * 3, y * 3, 64));
    if (w >= 3 && h >= 3) {
      if (j === 0 || i === 0) col = N.c3; else if (j === h - 1 || i === w - 1) col = N.c0;
    }
    if (n > 0.93) col = N.c4; // facet glints
    if (broad && w >= 6 && h >= 6 && part.name === 'guard') { // pink crescents on the guard's face
      const cx = (x - 8) / 1.5, cy = (y - 5.1) / 1.15;
      const r = Math.hypot(cx, cy);
      if (r > 0.55 && r < 0.8 && cy > -0.2) col = mix(N.pink, N.hot, 0.3);
    }
    if (broad && part.name.startsWith('guard_horn') && edge === 1) col = mix(N.pink, N.c3, 0.4);
    return col;
  }
  if (part.color === 'n_grip') { // grey metal grip with a soft sheen
    const sheen = g.u[0] !== 0 ? 1 - Math.abs((i + 0.5) / w - 0.35) * 2 : 0.2;
    return mix(mix(N.g0, N.g2, sheen), N.g3, n > 0.92 ? 0.4 : 0);
  }
  return null;
}

const K = {
  s0: hex('#0e0e13'), s1: hex('#18181f'), s2: hex('#24242e'), s3: hex('#363645'), s4: hex('#55556a'),
  f0: hex('#3d1a8a'), f1: hex('#6a32d6'), f2: hex('#9a62ff'), f3: hex('#d2b0ff'),
  gm0: hex('#7a2fd0'), gm1: hex('#b46cff'), gm2: hex('#f0d6ff'),
};
function darkPaint(part, g, i, j, w, h, pos) {
  const broad = g.u[2] === 0 && g.v[2] === 0;
  const n = hash(Math.floor(pos[0] * D), Math.floor(pos[1] * D), Math.floor(pos[2] * D), 27);
  const [x, y] = pos;
  const lastI = i === w - 1, lastJ = j === h - 1;
  if (part.color === 'd_blade') { // black steel, lit from the left: bright honed edge, darker right edge
    if (!broad) return i % 2 ? K.s3 : K.s4; // the cutting edges seen from the side
    if (i === 0) return K.s4;
    if (lastI) return K.s3;
    const fw = (DARK_FULLER.find(([y0, y1]) => y >= y0 && y < y1) || [0, 0, 0])[2];
    const dx = Math.abs(x - 8);
    if (fw && dx < fw + 0.5) return K.s0; // groove around the fuller
    let col = x < 8 ? K.s2 : K.s1;
    if (fw && dx < fw + 1) col = mix(col, K.f0, 0.35); // violet reflection next to the groove
    if (n > 0.96) col = K.s3; // scratches
    return col;
  }
  if (part.color === 'd_fuller' || part.color === 'd_spark') return K.f2; // one flat violet
  if (part.color === 'd_gem') { // faceted: dark outline, light upper-left facet, bright centre
    if (!broad) return K.gm0;
    if (i === 0 || j === 0) return K.gm1;
    if (lastI || lastJ) return K.gm0;
    return K.gm2;
  }
  if (part.color === 'd_bright') { // polished dark steel rings and knobs
    if (w >= 2 && h >= 2) { if (i === 0 || j === 0) return K.s4; if (lastI || lastJ) return K.s1; }
    return K.s3;
  }
  if (part.color === 'd_steel') { // black steel with bevels and an engraved line
    let col = n < 0.5 ? K.s1 : K.s2;
    if (w >= 3 && h >= 3) {
      if (i === 0 || j === 0) col = K.s3;
      else if (lastI || lastJ) col = K.s0;
      else if (part.name.startsWith('guard_arm') && j === Math.floor(h / 2)) col = K.s0; // engraving
    }
    if (n > 0.95) col = K.s3;
    return col;
  }
  if (part.color === 'd_grip') { // leather wrap: diagonal ridges
    const band = ((Math.floor(y * D) + Math.floor((x + pos[2]) * D)) % 3 + 3) % 3;
    return band === 0 ? K.s0 : band === 1 ? K.s2 : K.s1;
  }
  return null;
}

const R = {
  k0: hex('#33200f'), k1: hex('#4a3019'), k2: hex('#664324'), k3: hex('#855c34'), k4: hex('#a47a4a'),
  o0: hex('#5c3f22'), o1: hex('#7f5a33'), o2: hex('#a37a4a'), o3: hex('#c49a64'),
  m0: hex('#1c3d18'), m1: hex('#2c5a22'), m2: hex('#41802e'), m3: hex('#64a83f'),
  l0: hex('#163d1a'), l1: hex('#215a24'), l2: hex('#2f7d30'), l3: hex('#48a33d'), l4: hex('#73c853'), l5: hex('#a8ea78'),
  rib: hex('#c6f59a'), petal: hex('#f3a6cb'), pollen: hex('#ffe066'),
};
function rootPaint(part, g, i, j, w, h, pos) {
  const broad = g.u[2] === 0 && g.v[2] === 0;
  const n = hash(Math.floor(pos[0] * D), Math.floor(pos[1] * D), Math.floor(pos[2] * D), 29);
  const [x, y, z] = pos;
  const col = Math.floor((x + z) * D); // column around the shaft
  if (part.color === 'r_bark') { // dark bark: vertical ridges, lighter flecks
    const ridge = hash(col, Math.floor(y * D / 3), 30);
    let c = ridge < 0.3 ? R.k0 : ridge < 0.7 ? R.k1 : R.k2;
    if (n > 0.93) c = R.k3;
    if (part.name.startsWith('knot')) c = n > 0.5 ? R.k2 : R.k3;
    return c;
  }
  if (part.color === 'r_root') { // pale root wood with growth rings
    const ring = ((Math.floor(y * D) % 3) + 3) % 3;
    let c = ring === 0 ? R.o0 : n > 0.5 ? R.o1 : R.o2;
    if (i === 0 && w >= 2) c = R.o3;
    return c;
  }
  if (part.color === 'r_moss') return n < 0.35 ? R.m0 : n < 0.7 ? R.m1 : n < 0.92 ? R.m2 : R.m3;
  if (part.color === 'r_leaf') return i === 0 ? R.l3 : n > 0.5 ? R.l2 : R.l1;
  if (part.color === 'r_flower') return (i + j) % 3 === 1 ? R.pollen : R.petal;
  if (part.color === 'r_rib') return broad ? R.rib : R.l4;
  if (part.color === 'r_blade') { // living leaf: light centre, darker towards the edge, side veins, serrated rim
    if (!broad) return R.l2;
    const seg = ROOT_LEAF.find(([y0, y1]) => y >= y0 && y < y1) || ROOT_LEAF[0];
    const fr = Math.min(1, Math.abs(x - 8) / seg[2]);
    let c = fr < 0.35 ? R.l4 : fr < 0.7 ? R.l3 : R.l2;
    const vx = Math.floor(Math.abs(x - 8) * D), vy = Math.floor(y * D);
    if (fr > 0.2 && (vy - vx + 400) % 4 === 0) c = R.l5; // side veins running up and out
    if (i === 0 || i === w - 1) c = j % 2 ? R.l1 : R.l3; // serrated edge
    return c;
  }
  return null;
}

const H = {
  c0: hex('#4a2a1a'), c1: hex('#6e3d25'), c2: hex('#8f5232'), c3: hex('#ad6a42'), c4: hex('#c9875a'), c5: hex('#e3aa7c'),
  t0: hex('#191c23'), t1: hex('#262a33'), t2: hex('#353b47'), t3: hex('#4a5260'), t4: hex('#646d7e'),
  p0: hex('#1f4a43'), p1: hex('#2e6a5e'), p2: hex('#44917f'), bolt: hex('#e6fff6'), boltEdge: hex('#8ff0d4'),
  w0: hex('#2a1a10'), w1: hex('#3d2716'), w2: hex('#54371f'),
  e0: hex('#1a1412'), e1: hex('#2c221d'), e2: hex('#40322a'),
};
// lightning bolt on the rune panel (8 x 10 px at 2 px/unit), '#' = bolt
const BOLT = [
  '........',
  '....##..',
  '...##...',
  '...##...',
  '..#####.',
  '....##..',
  '...##...',
  '...#....',
  '..#.....',
  '........',
];
function stormPaint(part, g, i, j, w, h, pos) {
  const broad = g.u[2] === 0 && g.v[2] === 0;
  const n = hash(Math.floor(pos[0] * D), Math.floor(pos[1] * D), Math.floor(pos[2] * D), 31);
  const [x, y] = pos;
  const lastI = i === w - 1, lastJ = j === h - 1;
  const big = w >= 6 && h >= 6;
  const ring = Math.min(i, j, w - 1 - i, h - 1 - j); // distance from the face border
  if (part.color === 's_copper') {
    if (big) { // embossed plate: lit top, shaded bottom, a raised frame and corner studs
      if (ring === 0) return j === 0 || i === 0 ? H.c5 : H.c1;
      if (ring === 1) return H.c2; // groove inside the rim
      if ((i === 2 || i === w - 3) && (j === 2 || j === h - 3)) return H.c5; // studs
      if (part.name === 'head' && j === Math.floor(h / 2)) return H.c2; // seam
      return j < h / 3 ? H.c4 : j < (2 * h) / 3 ? H.c3 : H.c2;
    }
    if (h <= 2) return j === 0 ? H.c5 : H.c2; // thin rings: bright top edge
    if (i === 0 || j === 0) return H.c4;
    if (lastI || lastJ) return H.c1;
    return j < h / 2 ? H.c3 : H.c2;
  }
  if (part.color === 's_slate') {
    if (part.name.startsWith('face') && big) { // end plate: engraved square with a copper diamond
      if (ring === 0) return j === 0 || i === 0 ? H.t4 : H.t0;
      if (ring === 2) return H.t0; // engraved line
      const cx = (w - 1) / 2, cy = (h - 1) / 2;
      const dd = Math.abs(i - cx) + Math.abs(j - cy);
      if (dd <= 1) return H.c4;
      if (dd <= 2) return H.c2;
      return ring === 1 ? H.t3 : H.t2;
    }
    if (part.name.startsWith('band')) { // straps: bright top, notches
      if (j === 0) return H.t4;
      if (lastJ) return H.t0;
      return j % 3 === 0 ? H.t1 : H.t2;
    }
    if (i === 0 || j === 0) return H.t3;
    if (lastI || lastJ) return H.t0;
    return H.t2;
  }
  if (part.color === 's_rune') { // patina panel, glowing bolt in the middle
    if (!broad) return H.p0;
    if (part.name === 'pommel_gem') return i === 0 || j === 0 ? H.p2 : H.boltEdge;
    if (i === 0 || j === 0 || lastI || lastJ) return H.p0;
    const row = BOLT[Math.floor(j * BOLT.length / h)], ch = (k) => row[Math.floor(k * 8 / w)] === '#';
    if (ch(i)) return H.bolt;
    return H.p1;
  }
  if (part.color === 's_spark') return H.bolt;
  if (part.color === 's_rivet') return H.c5;
  if (part.color === 's_wood') { // straight grain with a darker growth line every few pixels
    if (j % 7 === 3) return H.w0;
    return i % 2 === 0 ? H.w1 : H.w2;
  }
  if (part.color === 's_leather') { // diagonal wrap: light ridge, body, dark seam
    const k = ((i + j) % 4 + 4) % 4;
    return k === 0 ? H.e2 : k === 3 ? H.e0 : H.e1;
  }
  return null;
}

const Q = {
  r0: hex('#3a0610'), r1: hex('#5c0b18'), r2: hex('#831322'), r3: hex('#a81d2b'), r4: hex('#cf3337'), r5: hex('#ef6a5c'),
  e0: hex('#d98f86'), e1: hex('#f6cfc6'), e2: hex('#fff0ea'),
  g0: hex('#5a3a0c'), g1: hex('#8c6219'), g2: hex('#c4912c'), g3: hex('#ecc153'), g4: hex('#fff0a8'),
  s0: hex('#120d13'), s1: hex('#1e171f'), s2: hex('#2d232c'), s3: hex('#43353f'),
  l0: hex('#1a0c0e'), l1: hex('#2e1518'), l2: hex('#46232a'),
  y0: hex('#6e0716'), y1: hex('#d4243a'), y2: hex('#ff9a94'), blood: hex('#ff3b45'), bloodDeep: hex('#c41526'),
};
function cleaverPaint(part, g, i, j, w, h, pos) {
  const broad = g.u[2] === 0 && g.v[2] === 0;
  const x = part.mirrored ? 16 - pos[0] : pos[0], y = pos[1]; // design-space x (before mirroring)
  const lastI = i === w - 1, lastJ = j === h - 1;
  const ring = Math.min(i, j, w - 1 - i, h - 1 - j);
  if (part.color === 'k_blade') { // crimson steel: dark at the spine, bright towards the edge, a polished band
    if (!broad) return Q.r2;
    const t = (x - 5.6) / 7; // 0 spine .. 1 edge
    let c = t < 0.15 ? Q.r1 : t < 0.45 ? Q.r2 : t < 0.75 ? Q.r3 : Q.r4;
    if (Math.abs(t - 0.62) < 0.04) c = Q.r5; // polished highlight line
    if (x > 6.4 && x < 8 && y > 4.5 && y < 18.1) c = Q.r0; // dark channel around the blood groove
    if (part.name === 'blade_1' && j === h - 1) c = Q.r0; // shadow under the guard
    return c;
  }
  if (part.color === 'k_edge') return broad ? (i === w - 1 ? Q.e2 : Q.e1) : Q.e0;
  if (part.color === 'k_blood') return broad ? (i === 0 ? Q.bloodDeep : Q.blood) : Q.bloodDeep;
  if (part.color === 'k_hole') return Q.s0;
  if (part.color === 'k_ruby') { if (!broad) return Q.y0; return i === 0 || j === 0 ? Q.y2 : lastI || lastJ ? Q.y0 : Q.y1; }
  if (part.color === 'k_gold') {
    if (w >= 3 && h >= 3) { if (i === 0 || j === 0) return Q.g4; if (lastI || lastJ) return Q.g1; return ring === 1 && w >= 5 ? Q.g2 : Q.g3; }
    return j === 0 ? Q.g4 : Q.g2;
  }
  if (part.color === 'k_stone') { // polished blackstone with a thin red vein
    if (i === 0 || j === 0) return Q.s3;
    if (lastI || lastJ) return Q.s0;
    if (part.name === 'spine' && broad && (Math.floor(y * D) % 6 === 0)) return Q.g2; // gold studs down the spine
    if (part.name === 'guard' && broad && j === Math.floor(h / 2)) return Q.r2; // red vein
    return Q.s2;
  }
  if (part.color === 'k_leather') { const k = ((i + j) % 4 + 4) % 4; return k === 0 ? Q.l2 : k === 3 ? Q.l0 : Q.l1; }
  return null;
}

function shade(part, g, i, j, w, h) {
  if (part.color.startsWith('k_')) {
    const s0 = (i + 0.5) / w, t0 = (j + 0.5) / h;
    return cleaverPaint(part, g, i, j, w, h, [0, 1, 2].map((k) => g.o[k] + g.u[k] * s0 + g.v[k] * t0));
  }
  if (part.color.startsWith('s_')) {
    const s0 = (i + 0.5) / w, t0 = (j + 0.5) / h;
    return stormPaint(part, g, i, j, w, h, [0, 1, 2].map((k) => g.o[k] + g.u[k] * s0 + g.v[k] * t0));
  }
  if (part.color.startsWith('r_')) {
    const s0 = (i + 0.5) / w, t0 = (j + 0.5) / h;
    return rootPaint(part, g, i, j, w, h, [0, 1, 2].map((k) => g.o[k] + g.u[k] * s0 + g.v[k] * t0));
  }
  if (part.color.startsWith('d_')) {
    const s0 = (i + 0.5) / w, t0 = (j + 0.5) / h;
    return darkPaint(part, g, i, j, w, h, [0, 1, 2].map((k) => g.o[k] + g.u[k] * s0 + g.v[k] * t0));
  }
  if (part.color.startsWith('n_')) {
    const s0 = (i + 0.5) / w, t0 = (j + 0.5) / h;
    return longPaint(part, g, i, j, w, h, [0, 1, 2].map((k) => g.o[k] + g.u[k] * s0 + g.v[k] * t0));
  }
  if (part.color.startsWith('e_')) {
    const s0 = (i + 0.5) / w, t0 = (j + 0.5) / h;
    return enderPaint(part, g, i, j, w, h, [0, 1, 2].map((k) => g.o[k] + g.u[k] * s0 + g.v[k] * t0));
  }
  if (part.color.startsWith('v_')) {
    const s0 = (i + 0.5) / w, t0 = (j + 0.5) / h;
    return voidPaint(part, g, i, j, w, h, [0, 1, 2].map((k) => g.o[k] + g.u[k] * s0 + g.v[k] * t0));
  }
  const [mat, base] = MAT[part.color];
  const ramp = RAMP[mat];
  const s = (i + 0.5) / w, t = (j + 0.5) / h;
  const pos = [0, 1, 2].map((k) => g.o[k] + g.u[k] * s + g.v[k] * t);
  const q = pos.map((v) => Math.floor(v * D)); // pixel-grid position, shared by touching faces
  const size = part.to.map((v, k) => v - part.from[k]);
  const longAxis = size.indexOf(Math.max(...size));
  const across = [0, 1, 2].filter((k) => k !== longAxis);
  let step = base;

  // bevel: lit top/left edge, shaded bottom/right edge (only on faces big enough to show it)
  if (w >= 3 && h >= 3) {
    if (j === 0 || i === 0) step += 1;
    else if (j === h - 1 || i === w - 1) step -= 1;
    else if (w >= 10 && h >= 10 && (j === 1 || i === 1)) step += 1; // second bevel ring on big faces
  } else if (h >= 4 && w <= 2) {
    if (j === 0) step += 1; else if (j === h - 1) step -= 1;
  }
  // noise
  const n = hash(q[0], q[1], q[2], 7);
  if (n < 0.05) step -= 1; else if (n > 0.96) step += 1;
  // blades: darker at the spine (low x), brighter towards the cutting edge (high x)
  if ((mat === 'red' || mat === 'void') && size[0] >= 2) {
    const tx = (pos[0] - part.from[0]) / size[0];
    step += Math.round((tx - 0.45) * 1.8);
  }

  // per-material patterns
  const along = q[longAxis];
  if (mat === 'wood' || mat === 'wood_dark') {
    const col = q[across[0]] * 31 + q[across[1]];
    if (hash(col, Math.floor(along / 3), 1) < 0.3) step -= 1; // grain streaks
    if (hash(col, along, 2) > 0.96) step -= 2; // knots
  }
  if (mat === 'leaf' && size[longAxis] >= 2) {
    const mid = (part.from[across[0]] + part.to[across[0]]) / 2;
    if (Math.abs(pos[across[0]] - mid) < 0.5 / D + 0.01 && longAxis === 1) step += 1; // vein
  }
  if (mat === 'void' && hash(q[0], q[1], q[2], 3) > 0.955) return hex(RAMP.cyan[3]); // sparks
  if (mat === 'abyss') { // starry black: a faint nebula and a few pink/blue specks
    const h2 = hash(q[0], q[1], q[2], 13);
    if (h2 > 0.975) return hex(h2 > 0.988 ? '#f6c8ff' : '#7a6cff');
    return hex(ramp[(hash(Math.floor(q[0] / 2), Math.floor(q[1] / 3), q[2], 17) > 0.6) ? 2 : 1]);
  }
  if (mat === 'rim') step += (q[1] % 3 === 0) ? 1 : 0; // shimmering glow
  if (mat === 'ash' && (q[1] + q[0] + q[2]) % 3 === 0) step -= 1; // spiral wrap
  if (mat === 'steel' && w >= 6 && h >= 6 && (i + j) % 7 === 0 && hash(q[0], q[1], q[2], 5) > 0.7) step += 1; // scratches
  if (mat === 'leather' && Math.abs(along % 3) === 0) step -= 1; // wrap
  if (mat === 'slate') { // dressed stone: faint chisel blocks like the altar
    if (w >= 6 && h >= 6 && (i % 5 === 4 || j % 4 === 3)) step -= 1;
    else if (hash(q[0], q[1], q[2], 9) > 0.85) step += 1;
  }
  if (mat === 'copper' && w >= 8 && h >= 8 && (j % 4 === 3 || (i + (Math.floor(j / 4) % 2) * 3) % 6 === 5)) step -= 1; // block joints
  if (mat === 'patina' && w >= 3 && h >= 3 && (i + j) % 3 === 0) step += 1; // glowing rune
  if (mat === 'storm' || mat === 'cyan' || mat === 'gold') {
    if (w >= 3 && h >= 3 && i > 0 && j > 0 && i < w - 1 && j < h - 1 && (i + j) % 4 === 1) step += 1; // glint
  }
  return hex(ramp[Math.max(0, Math.min(ramp.length - 1, step))]);
}

// ---------- texture atlas: shelf-pack all faces of a weapon ----------
function buildTexture(parts) {
  const rects = [];
  for (const part of parts) for (const f of FACES) {
    const g = faceGeom(part, f);
    rects.push({ part, f, g, w: px(len(g.u)), h: px(len(g.v)) });
  }
  const order = rects.slice().sort((a, b) => b.h - a.h || b.w - a.w);
  for (let T = 16; ; T *= 2) {
    let x = 0, y = 0, rowH = 0, fits = true;
    for (const r of order) {
      if (x + r.w > T) { x = 0; y += rowH; rowH = 0; }
      if (r.w > T || y + r.h > T) { fits = false; break; }
      r.x = x; r.y = y; x += r.w; rowH = Math.max(rowH, r.h);
    }
    if (!fits) continue;
    const img = Buffer.alloc(T * T * 4);
    for (const r of rects) {
      r.pixels = [];
      for (let j = 0; j < r.h; j++) for (let i = 0; i < r.w; i++) {
        const col = shade(r.part, r.g, i, j, r.w, r.h);
        r.pixels.push(col);
        const o = ((r.y + j) * T + r.x + i) * 4;
        img[o] = col[0]; img[o + 1] = col[1]; img[o + 2] = col[2]; img[o + 3] = col[3] ?? 255;
      }
    }
    return { T, rects, png: png(T, T, img) };
  }
}

// ---------- writers ----------
const dirs = {
  bb: path.join(out, 'blockbench'),
  model: path.join(out, 'src', 'main', 'resources', 'assets', NS, 'models', 'item'),
  tex: path.join(out, 'src', 'main', 'resources', 'assets', NS, 'textures', 'item'),
  prev: path.join(out, 'preview'),
};
Object.values(dirs).forEach((d) => fs.mkdirSync(d, { recursive: true }));
const previews = [];

for (const [id, parts] of Object.entries(W)) {
  D = DENSITY[id] ?? 2;
  // Minecraft only accepts element coordinates in -16..32: move a weapon down if it reaches past the top
  const top = Math.max(...parts.map((p) => p.to[1]));
  const dy = top > 32 ? 32 - Math.ceil(top) : 0;
  const sh = (v) => (dy ? [v[0], +(v[1] + dy).toFixed(3), v[2]] : v);
  const atlas = buildTexture(parts);
  const { T } = atlas;
  const rectOf = (part, f) => atlas.rects.find((r) => r.part === part && r.f === f);
  fs.writeFileSync(path.join(dirs.tex, `${id}.png`), atlas.png);

  const javaModel = {
    credit: 'Mythic Weapons (generated by tools/gen-models.mjs, edit in Blockbench)',
    texture_size: [T, T],
    textures: { 0: `${NS}:item/${id}`, particle: `${NS}:item/${id}` },
    elements: parts.map((p) => ({
      name: p.name, from: sh(p.from), to: sh(p.to),
      ...(p.rot ? { rotation: { angle: p.rot.angle, axis: p.rot.axis, origin: sh(p.rot.origin) } } : {}),
      ...(GLOW.has(p.color) ? { forge_data: { block_light: 15, sky_light: 15 } } : {}), // full bright: glows in the dark
      faces: Object.fromEntries(FACES.map((f) => {
        const r = rectOf(p, f), k = 16 / T;
        return [f, { uv: [r.x * k, r.y * k, (r.x + r.w) * k, (r.y + r.h) * k], texture: '#0' }];
      })),
    })),
    display: DISPLAY,
  };
  fs.writeFileSync(path.join(dirs.model, `${id}.json`), JSON.stringify(javaModel, null, 2));

  const elements = parts.map((p, n) => ({
    name: p.name, box_uv: false, rescale: false, locked: false, render_order: 'default', allow_mirror_modeling: true,
    from: sh(p.from), to: sh(p.to), autouv: 0, color: n % 8,
    ...(p.rot ? { rotation: [0, 0, 0].map((_, i) => (['x', 'y', 'z'][i] === p.rot.axis ? p.rot.angle : 0)), origin: sh(p.rot.origin) } : { origin: [8, 8, 8] }),
    faces: Object.fromEntries(FACES.map((f) => {
      const r = rectOf(p, f);
      return [f, { uv: [r.x, r.y, r.x + r.w, r.y + r.h], texture: 0 }];
    })),
    type: 'cube', uuid: crypto.randomUUID(),
  }));
  const bb = {
    meta: { format_version: '4.10', model_format: 'java_block', box_uv: false },
    name: id, parent: '', ambientocclusion: true, front_gui_light: false, visible_box: [1, 1, 0],
    variable_placeholders: '', variable_placeholder_buttons: [],
    unhandled_root_fields: {},
    resolution: { width: T, height: T },
    elements,
    outliner: elements.map((e) => e.uuid),
    textures: [{
      path: '', name: `${id}.png`, folder: 'item', namespace: NS, id: '0', group: '', width: T, height: T, uv_width: T, uv_height: T,
      particle: true, use_as_default: false, layers_enabled: false, sync_to_project: '', render_mode: 'default', render_sides: 'auto',
      frame_time: 1, frame_order_type: 'loop', frame_order: '', frame_interpolate: false, visible: true, internal: true, saved: true,
      uuid: crypto.randomUUID(), relative_path: `../src/main/resources/assets/${NS}/textures/item/${id}.png`,
      source: `data:image/png;base64,${atlas.png.toString('base64')}`,
    }],
    display: DISPLAY,
  };
  fs.writeFileSync(path.join(dirs.bb, `${id}.bbmodel`), JSON.stringify(bb));

  const prev = renderPreview(parts, atlas);
  fs.writeFileSync(path.join(dirs.prev, `${id}.png`), png(prev.S, prev.S, prev.img));
  previews.push(prev);
}

// all previews side by side, for a quick look
{
  const S = previews[0].S, sheetW = S * previews.length, sheet = Buffer.alloc(sheetW * S * 4);
  previews.forEach(({ img }, n) => {
    for (let y = 0; y < S; y++) img.copy(sheet, (y * sheetW + n * S) * 4, y * S * 4, (y + 1) * S * 4);
  });
  fs.writeFileSync(path.join(dirs.prev, 'all.png'), png(sheetW, S, sheet));
}

function GLOW_ALPHA(r) { return (r.pixels.some((p) => (p[3] ?? 255) < 255) ? 1 : 0); }
// ---------- isometric software preview: textured faces, z-buffer ----------
function renderPreview(parts, atlas) {
  const S = 512, scale = +(process.env.PREVIEW_SCALE || 15);
  const img = Buffer.alloc(S * S * 4), zbuf = new Float32Array(S * S).fill(-Infinity);
  for (let i = 0; i < S * S; i++) { img[i * 4] = 34; img[i * 4 + 1] = 32; img[i * 4 + 2] = 41; img[i * 4 + 3] = 255; }
  const rotPt = (p, r) => {
    if (!r) return p;
    const a = (r.angle * Math.PI) / 180, [ox, oy, oz] = r.origin;
    let [x, y, z] = [p[0] - ox, p[1] - oy, p[2] - oz];
    if (r.axis === 'z') [x, y] = [x * Math.cos(a) - y * Math.sin(a), x * Math.sin(a) + y * Math.cos(a)];
    if (r.axis === 'y') [x, z] = [x * Math.cos(a) + z * Math.sin(a), -x * Math.sin(a) + z * Math.cos(a)];
    if (r.axis === 'x') [y, z] = [y * Math.cos(a) - z * Math.sin(a), y * Math.sin(a) + z * Math.cos(a)];
    return [x + ox, y + oy, z + oz];
  };
  // view: rotate around y by 35°, then x by 20°; weapon tilted 45° (gui-like) around view z
  const front = !!process.env.PREVIEW_FRONT; // straight-on view, for comparing with a drawing
  const ya = front ? 0 : (35 * Math.PI) / 180, xa = front ? 0 : (20 * Math.PI) / 180, za = front ? 0 : (-45 * Math.PI) / 180;
  const view = ([x, y, z]) => {
    x -= 8; y -= front ? 9 : 7; z -= 8;
    [x, z] = [x * Math.cos(ya) + z * Math.sin(ya), -x * Math.sin(ya) + z * Math.cos(ya)];
    [y, z] = [y * Math.cos(xa) - z * Math.sin(xa), y * Math.sin(xa) + z * Math.cos(xa)];
    [x, y] = [x * Math.cos(za) - y * Math.sin(za), x * Math.sin(za) + y * Math.cos(za)];
    return [S / 2 + x * scale, S / 2 - y * scale, z];
  };
  const light = { north: 0.8, south: 0.8, east: 0.62, west: 0.62, up: 1.0, down: 0.5 };
  const ordered = atlas.rects.slice().sort((a, b) => GLOW_ALPHA(a) - GLOW_ALPHA(b));
  for (const r of ordered) {
    const { o, u, v } = r.g;
    const P = (pt) => view(rotPt(pt, r.part.rot));
    const p0 = P(o), pu = P(o.map((k, i) => k + u[i])), pv = P(o.map((k, i) => k + v[i]));
    const ux = pu[0] - p0[0], uy = pu[1] - p0[1], vx = pv[0] - p0[0], vy = pv[1] - p0[1];
    const det = ux * vy - uy * vx;
    if (Math.abs(det) < 1e-6) continue;
    const xs = [p0[0], pu[0], pv[0], pu[0] + vx], ys = [p0[1], pu[1], pv[1], pu[1] + vy];
    const x0 = Math.max(0, Math.floor(Math.min(...xs))), x1 = Math.min(S - 1, Math.ceil(Math.max(...xs)));
    const y0 = Math.max(0, Math.floor(Math.min(...ys))), y1 = Math.min(S - 1, Math.ceil(Math.max(...ys)));
    for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) {
      const dx = x + 0.5 - p0[0], dy = y + 0.5 - p0[1];
      const s = (dx * vy - dy * vx) / det, t = (ux * dy - uy * dx) / det;
      if (s < 0 || s >= 1 || t < 0 || t >= 1) continue;
      const z = p0[2] + s * (pu[2] - p0[2]) + t * (pv[2] - p0[2]);
      if (z <= zbuf[y * S + x]) continue;
      const px0 = r.pixels[Math.floor(t * r.h) * r.w + Math.floor(s * r.w)];
      const al = (px0[3] ?? 255) / 255;
      if (al === 0) continue;
      if (al < 1) {
        const k2 = (y * S + x) * 4;
        for (let c2 = 0; c2 < 3; c2++) img[k2 + c2] = Math.min(255, Math.round(img[k2 + c2] + px0[c2] * al)); // additive glow
        continue;
      }
      zbuf[y * S + x] = z;
      const col = mul(r.pixels[Math.floor(t * r.h) * r.w + Math.floor(s * r.w)], light[r.f]);
      const k = (y * S + x) * 4;
      img[k] = col[0]; img[k + 1] = col[1]; img[k + 2] = col[2];
    }
  }
  return { S, img };
}
console.log('ok', Object.keys(W).join(', '));
