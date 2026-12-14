import test from 'node:test';
import { readFile } from 'node:fs/promises';
import assert from 'node:assert/strict';
import { buildCatalog, selectRandomVideo } from '../src/catalog.js';

const groups = {
  '@first': [{ url: 'https://www.youtube.com/watch?v=aaaaaaaaaaa', modes: ['morning', 'day'] }],
  '@second': [{ url: 'https://www.youtube.com/watch?v=bbbbbbbbbbb', modes: ['day'] }],
};
const metadata = {
  aaaaaaaaaaa: { title: 'Full body stretch', author: 'First', channel: '@first', durationSeconds: 900 },
  bbbbbbbbbbb: { title: 'Work break', author: 'Second', channel: '@second', durationSeconds: 300 },
};

test('builds mode assignments and accepts an explicitly curated longer video', () => {
  const catalog = buildCatalog(groups, metadata);
  assert.deepEqual(catalog.videos.map(({ id, modes, durationSeconds }) => ({ id, modes, durationSeconds })), [
    { id: 'aaaaaaaaaaa', modes: ['morning', 'day'], durationSeconds: 900 },
    { id: 'bbbbbbbbbbb', modes: ['day'], durationSeconds: 300 },
  ]);
  assert.deepEqual(catalog.channels.map(channel => channel.key), ['@first', '@second']);
});

test('rejects missing, unknown and repeated modes, duplicate films and wrong ownership', () => {
  for (const modes of [[], ['evening'], ['day', 'day']]) {
    assert.throws(() => buildCatalog({ '@first': [{ ...groups['@first'][0], modes }] }, metadata), /mode/i);
  }
  assert.throws(() => buildCatalog({ '@first': [groups['@first'][0], groups['@first'][0]] }, metadata), /duplicate/i);
  assert.throws(() => buildCatalog(groups, { ...metadata, bbbbbbbbbbb: { ...metadata.bbbbbbbbbbb, channel: '@first' } }), /channel|belong/i);
});

test('rejects non-YouTube links and unavailable or invalid metadata', () => {
  assert.throws(() => buildCatalog({ '@first': [{ url: 'https://example.com/watch?v=aaaaaaaaaaa', modes: ['day'] }] }, metadata), /URL|YouTube/i);
  assert.throws(() => buildCatalog(groups, {}), /metadata/i);
  for (const durationSeconds of [0, -1, null, '300']) {
    assert.throws(() => buildCatalog(groups, { ...metadata, aaaaaaaaaaa: { ...metadata.aaaaaaaaaaa, durationSeconds } }), /duration/i);
  }
});

test('requires a configured start to be a whole second inside the video', () => {
  const withStart = startSeconds => ({ '@first': [{ ...groups['@first'][0], startSeconds }] });
  assert.equal(buildCatalog(withStart(16), metadata).videos[0].startSeconds, 16);
  for (const startSeconds of [0, -1, 0.5, '16', 900]) {
    assert.throws(() => buildCatalog(withStart(startSeconds), metadata), /startSeconds/);
  }
});

test('shares the channel and video selection contract with Android', async () => {
  const { catalog, draws } = JSON.parse(await readFile(new URL('./fixtures/catalog-selection.json', import.meta.url), 'utf8'));
  for (const { mode, exclude, random, expected } of draws) {
    const candidates = catalog.videos.filter(video => video.modes.includes(mode) && video.id !== exclude);
    assert.equal(selectRandomVideo(candidates, () => random.shift()).id, expected);
  }
  assert.equal(selectRandomVideo([]), null);
});
