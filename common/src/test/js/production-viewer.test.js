// Unit tests of the production viewer's pure modules (no DOM). Run by ProductionViewerJsTest, or directly:
//   node --test common/src/test/js/production-viewer.test.js
'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const DIR = path.join(__dirname, '..', '..', 'showcase', 'resources', 'production-viewer', 'modules');
const context = vm.createContext({});
for (const file of ['format.js', 'data.js', 'time-axis.js', 'store.js', 'compare.js', 'panels.js', 'hash.js']) {
  vm.runInContext(fs.readFileSync(path.join(DIR, file), 'utf8'), context, { filename: file });
}
const BCV = context.BCV;
const plain = (value) => JSON.parse(JSON.stringify(value));

test('series decode from constant, runs and plain encodings', () => {
  assert.deepEqual(plain(BCV.data.decode({ c: 4 }, 3)), [4, 4, 4]);
  assert.deepEqual(plain(BCV.data.decode({ r: [null, 1, 2, 2, 5, 1] }, 4)), [null, 2, 2, 5]);
  assert.deepEqual(plain(BCV.data.decode({ v: [1, null, 3] }, 3)), [1, null, 3]);
  assert.deepEqual(plain(BCV.data.decode(undefined, 2)), [null, null]);
});

test('the embedded data is found in a viewer page or read as JSON', () => {
  const page = '<html><script id="sim-data" type="application/json">{"meta":{"hours":2}}</script></html>';
  assert.equal(BCV.data.extract(page).meta.hours, 2);
  assert.equal(BCV.data.extract(' {"meta":{"hours":3}}').meta.hours, 3);
  assert.throws(() => BCV.data.extract('<html></html>'));
});

test('a dataset answers by town and key and groups towns by biome or kit', () => {
  const data = new BCV.data.Dataset({
    hours: [0, 1, 2],
    towns: [{ name: 'Zeta', biome: 'test:caves', kit: 'K1' }, { name: 'Alpha', biome: 'test:caves', kit: 'K2' },
      { name: 'Beta', biome: 'minecraft:desert', kit: 'K1' }],
    resources: [{ id: 'unobtainium', name: 'Unobtainium' }],
    series: [{ 'stock:unobtainium': { r: [1, 2, 3, 1] } }, {}, {}],
    global: { hours: [0, 2], series: { 'price:unobtainium': { v: [2, 3] } } },
    auctions: { unobtainium: { listed: { c: 1 } } }
  });
  assert.deepEqual(plain(data.series(0, 'stock:unobtainium')), [1, 1, 3]);
  assert.equal(data.series(1, 'stock:unobtainium'), null);
  assert.deepEqual(plain(data.globalSeries('price:unobtainium')), [2, 3]);
  assert.deepEqual(plain(data.auctionSeries('unobtainium', 'listed')), [1, 1, 1]);
  assert.equal(data.townByName.Alpha, 1);
  assert.deepEqual(plain(data.groups('biome').map((g) => [g.name, g.towns])), [['test:caves', [0, 1]], ['desert', [2]]]);
  assert.deepEqual(plain(data.groups('kit').map((g) => g.towns)), [[0, 2], [1]]);
  assert.deepEqual(plain(BCV.panels.metrics(data, 'stock').map((m) => m.id)), ['unobtainium']);
  assert.deepEqual(plain(BCV.panels.metrics(data, 'price').map((m) => m.id)), ['unobtainium'], 'global price alone counts');
});

test('hours read as minutes and hours on short spans, days and hours on long ones', () => {
  assert.equal(BCV.time.label(0, 2), '0m');
  assert.equal(BCV.time.label(0.5, 2), '30m');
  assert.equal(BCV.time.label(1.5, 2), '1h 30m');
  assert.equal(BCV.time.label(2, 2), '2h');
  assert.equal(BCV.time.label(12, 300), '12h');
  assert.equal(BCV.time.label(24, 300), '1d');
  assert.equal(BCV.time.label(60, 300), '2d 12h');
  assert.equal(BCV.time.label(300, 1000), '12.5d');
});

test('axis ticks use round steps and stay inside the range', () => {
  const short = plain(BCV.time.ticks(0, 2, 6));
  assert.deepEqual(short, [0, 0.5, 1, 1.5, 2]);
  const long = plain(BCV.time.ticks(0, 300, 6));
  assert.ok(long.every((t) => t % 24 === 0 || t % 48 === 0), long.join());
  assert.ok(long[0] >= 0 && long[long.length - 1] <= 300);
  const offset = plain(BCV.time.ticks(0.3, 0.9, 4));
  assert.ok(offset.every((t) => t >= 0.3 && t <= 0.9), offset.join());
});

test('presets pick the end of the run, All picks the whole run', () => {
  assert.deepEqual(plain(BCV.time.preset(6, 0, 300)), [294, 300]);
  assert.deepEqual(plain(BCV.time.preset(Infinity, 0, 300)), [0, 300]);
  assert.deepEqual(plain(BCV.time.preset(24, 0, 2)), [0, 2]);
});

test('the nearest point is found by hour', () => {
  const xs = [0, 1, 2, 4];
  assert.equal(BCV.time.indexAt(xs, -1), 0);
  assert.equal(BCV.time.indexAt(xs, 1.4), 1);
  assert.equal(BCV.time.indexAt(xs, 1.6), 2);
  assert.equal(BCV.time.indexAt(xs, 9), 3);
});

test('compare lists the metrics that moved most first', () => {
  const rows = plain(BCV.compare.diff({ a: 100, b: 10, c: 0, only: 1 }, { a: 110, b: 5, c: 3 }));
  assert.deepEqual(rows.map((r) => r.key), ['c', 'b', 'a']);
  assert.equal(rows[1].percent, -50);
  assert.equal(rows[0].percent, null, 'Infinity serialises as null: a metric that was 0');
});

test('numbers format with units and compact suffixes', () => {
  assert.equal(BCV.format.number(1234567, true), '1.23M');
  assert.equal(BCV.format.number(12345, true), '12.3k');
  assert.equal(BCV.format.number(1234.4), '1,234');
  assert.equal(BCV.format.number(0.12345), '0.123');
  assert.equal(BCV.format.withUnit(55, '%'), '55%');
  assert.equal(BCV.format.withUnit(3, 'WU'), '3 WU');
  assert.notEqual(BCV.format.colour(0), BCV.format.colour(1));
  assert.match(BCV.format.colour(40), /^hsl\(/);
});

test('the store tells listeners which keys changed', () => {
  const store = new BCV.Store({ a: 1, b: 2 });
  const seen = [];
  store.subscribe((keys) => seen.push(keys.join()));
  store.set({ a: 1, b: 3 });
  store.set({ a: 1 });
  assert.deepEqual(seen, ['b']);
});

test('the address restores a view and ignores what the run does not have', () => {
  const data = new BCV.data.Dataset({
    hours: [0, 10], towns: [{ name: 'Zeta Hold' }, { name: 'Alpha' }],
    resources: [{ id: 'food', name: 'Food' }], stats: [{ id: 'pop', label: 'Population', unit: '' }],
    series: [{ 'stat:pop': { c: 5 }, 'stock:food': { c: 1 } }, {}]
  });
  const state = { data, full: [0, 10], view: [0, 10], panels: [], selected: { 0: true, 1: true }, groupBy: 'biome',
    overlays: { limits: true, global: true } };
  const patch = BCV.hash.patch('#panels=stock:food,stock:gold,stats:pop&towns=Zeta%20Hold,Nobody&view=2-5' +
    '&overlays=global,bogus&group=kit', state);
  assert.deepEqual(plain(patch.panels), [{ category: 'stock', metric: 'food' }, { category: 'stats', metric: 'pop' }]);
  assert.deepEqual(plain(patch.selected), { 0: true });
  assert.deepEqual(plain(patch.view), [2, 5]);
  assert.deepEqual(plain(patch.overlays), { limits: false, global: true });
  assert.equal(patch.groupBy, 'kit');
  Object.assign(state, patch);
  assert.deepEqual(plain(BCV.hash.patch(BCV.hash.build(state), state)), plain(patch), 'build and patch round-trip');

  // Out-of-range view and malformed percent-encoding are ignored safely instead of inverting or throwing
  assert.equal(BCV.hash.patch('#view=200-300&towns=%E0%A4%A', state).view, undefined);

  // Town names containing commas round-trip cleanly
  const commaData = new BCV.data.Dataset({
    hours: [0, 10], towns: [{ name: 'North, East' }, { name: 'South' }],
    resources: [], stats: [], series: [{}, {}]
  });
  const commaState = { data: commaData, full: [0, 10], view: [0, 10], panels: [], selected: { 0: true },
    groupBy: 'biome', overlays: {} };
  const rebuilt = BCV.hash.patch(BCV.hash.build(commaState), commaState);
  assert.deepEqual(plain(rebuilt.selected), { 0: true });
});

test('a panel draws each selected town, its limits as overlays, and the compared run dashed by town name', () => {
  const raw = {
    hours: [0, 1], towns: [{ name: 'Zeta' }, { name: 'Alpha' }],
    resources: [{ id: 'food', name: 'Food' }], stats: [{ id: 'pop', label: 'Population', unit: '' },
      { id: 'pop_cap', label: 'Population cap', unit: '' }],
    series: [{ 'stat:pop': { v: [1, 2] }, 'stat:pop_cap': { c: 10 } }, { 'stat:pop': { v: [3, 4] } }],
    markers: [{ hours: 0.5, town: 0, kind: 'research', label: 'x 1' }, { hours: 1, town: -1, kind: 'reload', label: 'r' }]
  };
  const data = new BCV.data.Dataset(raw);
  const other = new BCV.data.Dataset({ hours: [0, 1], towns: [{ name: 'Alpha' }], series: [{ 'stat:pop': { c: 9 } }] }, 'B');
  const state = { data, compare: other, colours: ['#a', '#b'], selected: { 0: true, 1: true },
    overlays: { limits: true, research: true, events: true } };
  const model = BCV.panels.model(state, { category: 'stats', metric: 'pop' });
  const labels = model.lines.map((l) => l.label);
  assert.deepEqual(plain(labels), ['Zeta', 'Alpha', 'Alpha (B)', 'Zeta population cap']);
  assert.equal(model.lines[2].dash.length, 2, 'compared run is dashed');
  assert.equal(model.lines[3].overlay, true, 'limits are overlays');
  assert.deepEqual(plain(model.markers.map((m) => m.label)), ['Zeta: x 1', 'r']);
  state.selected = { 1: true };
  assert.deepEqual(plain(BCV.panels.model(state, { category: 'stats', metric: 'pop' }).markers.map((m) => m.label)), ['r'],
    'research markers follow the town selection');
});
