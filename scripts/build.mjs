#!/usr/bin/env node
import { cp, mkdir, readFile, rm, writeFile } from 'node:fs/promises';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import { buildCatalog, MODES, views } from '../src/catalog.js';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const source = join(root, 'src');
const output = join(root, 'dist');

async function main() {
  const catalogOnly = process.argv.includes('--catalog-only');
  const [groups, metadata] = await Promise.all([
    readFile(join(root, 'videos.json'), 'utf8').then(JSON.parse),
    readFile(join(root, 'video-metadata.json'), 'utf8').then(JSON.parse),
  ]);
  const catalog = buildCatalog(groups, metadata);
  const catalogJson = JSON.stringify(catalog, null, 2) + '\n';
  if (catalogOnly) {
    await mkdir(output, { recursive: true });
    await writeFile(join(output, 'catalog.json'), catalogJson);
    console.log(`Built ${catalog.videos.length} videos into dist/catalog.json.`);
    return;
  }

  const template = await readFile(join(source, 'index.html'), 'utf8');
  await rm(output, { recursive: true, force: true });
  await mkdir(output);
  for (const file of ['app.js', 'catalog.js', 'styles.css', 'sun.svg', 'manifest.webmanifest', 'icon-192.png', 'icon-512.png']) {
    await cp(join(source, file), join(output, file));
  }
  await writeFile(join(output, 'catalog.json'), catalogJson);
  await writeFile(join(output, '.nojekyll'), '');
  for (const path of ['', ...MODES]) {
    const view = views[path] ?? { title: 'Daily Movement', greeting: 'Daily Movement' };
    const page = template.replaceAll('__ASSET_PREFIX__', path ? '../' : './')
      .replaceAll('__MODE__', path || 'auto')
      .replaceAll('__GREETING__', view.greeting)
      .replaceAll('__PAGE_TITLE__', view.title);
    await mkdir(join(output, path), { recursive: true });
    await writeFile(join(output, path, 'index.html'), page);
  }
  console.log(`Built ${catalog.videos.length} videos across ${catalog.channels.length} channels into dist/.`);
}

main().catch(error => {
  console.error(`Build failed: ${error.message}`);
  process.exitCode = 1;
});
