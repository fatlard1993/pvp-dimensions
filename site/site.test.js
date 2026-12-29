import { existsSync, mkdtempSync, readFileSync, readdirSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

import { buildSite } from '@vanilla-bean/components/app/docsSite';
import { afterAll, beforeAll, describe, expect, test } from 'bun:test';

import { withSettings } from './settings';
import { read, sectionOf, site, withReadme } from './site';

const root = join(import.meta.dir, '..');
const text = path => readFileSync(join(root, path), 'utf8');

const README =
	'# Mod\n\nWhat it is.\n\n## Owners\n\nAll of it.\n\n### Installing\n\nPut it in. See [Trust](docs/trust.md), [Fabric](https://fabricmc.net) and ![a shot](screenshots/a.jpg).\n\n```markdown\n### Not a heading\n```\n\nThen start it.\n\n### Next\n\nMore.\n';

test('a section runs to the next heading as high, past a heading written in a code block', () => {
	const section = sectionOf(README, 'Installing');

	expect(section).toStartWith('Put it in.');
	expect(section).toContain('### Not a heading');
	expect(section).toEndWith('Then start it.');
	expect(sectionOf(README, 'Owners')).toEndWith('More.');
	expect(() => sectionOf(README, 'Gone')).toThrow('no section "Gone"');
});

test("a section put in a page links from the page's folder", () => {
	const page = withReadme('site/pages/owners.md', '# Owners\n\n<!-- README: Installing -->\n', README);

	expect(page).toContain('[Trust](../../docs/trust.md)');
	expect(page).toContain('[Fabric](https://fabricmc.net)');
	expect(page).toContain('![a shot](../../screenshots/a.jpg)');
});

const FACTS = {
	settings: [
		{ key: 'fog', tab: 'Arena', label: 'Fog', help: 'How far', kind: 'number', stops: [[0, 'None'], [2, 'Soup (32)'], [5, '5 chunks']], starts: 'None', default: 0, file: ['fog'] },
		{ key: 'layer.0.block', tab: 'Arena', label: 'Layer 1', help: '', kind: 'blockref', starts: 'Stone', file: ['layers'], shows: [['Ground', ['Made']], [['Material', ['Layers', 'Both']]]] },
		{ key: 'name', tab: 'Game', label: 'Name', help: '', kind: 'text', longest: 24, starts: 'New', file: ['name'] },
	],
};

test("a tab's settings each get a heading, and a link to it", () => {
	const page = withSettings('## Arena\n\n<!-- SETTINGS: Arena -->\n', FACTS);

	expect(page).toContain('[`fog`](#fog) [`layer.N.block`](#layernblock)');
	expect(page).toContain('### `fog`\n\n**Fog**. How far.');
	expect(page).toContain('0 to 5. The editor steps through 0 (None), 2 (Soup (32)), 5.');
	expect(page).toContain('**Appears with** Ground: Made, then Material: Layers or Both');
	expect(page).toContain('**In a file** `layers`');
	expect(page).not.toContain('`name`');
	expect(() => withSettings('<!-- SETTINGS: Gone -->', FACTS)).toThrow('no tab "Gone"');
});

// settings.json is written by the running mod, so it goes stale when a setting is added: shots/take facts writes it again
test("everything a preset's file holds is on the settings page", async () => {
	const java = text('src/main/java/justfatlard/pvp_dimensions/preset/Presets.java');
	const keys = [...java.matchAll(/\bjson\.add(?:Property)?\("(\w+)"/g)].map(([, key]) => key);
	const page = await read('site/pages/settings.md');

	expect(keys.length).toBeGreaterThan(100);
	expect(keys.filter(key => !page.includes(`\`${key}\``))).toEqual([]);
});

describe('the pages', () => {
	let outdir;
	let pages;

	// The build throws on a link to no page or section, and on a picture that isn't there
	beforeAll(async () => {
		outdir = mkdtempSync(join(tmpdir(), 'docs-site-'));
		pages = await buildSite(site, { root, shell: join(root, 'site/index.html'), outdir, read });
	});

	afterAll(() => rmSync(outdir, { recursive: true, force: true }));

	test('every page is built with a heading of its own, and a link to a section stays on its page', () => {
		for (const { route } of pages) {
			const html = readFileSync(join(outdir, route, 'index.html'), 'utf8');

			expect(html).toContain('<main id="plain-page">\n<h1');
			expect(html).not.toMatch(/href="#/);
		}
	});

	test('every doc and page is on the site', () => {
		const markdown = folder =>
			readdirSync(join(root, folder))
				.filter(name => name.endsWith('.md'))
				.map(name => `${folder}/${name}`);
		const sources = pages.map(({ source }) => source);

		expect([...markdown('docs'), ...markdown('site/pages')].filter(path => !sources.includes(path))).toEqual([]);
	});

	test('a link to a file on GitHub names one the repository has', () => {
		const files = pages.flatMap(({ html }) =>
			[...html.matchAll(new RegExp(`href="${site.repository}/blob/main/([^"#]+)`, 'g'))].map(([, file]) => file),
		);

		expect(files.filter(file => !existsSync(join(root, file)))).toEqual([]);
	});

	test('every picture says what it shows, and none is left over', async () => {
		const written = await Promise.all(['README.md', ...pages.map(({ source }) => source)].map(text));
		// Written as markdown, or as HTML in a grid; the README's badge is ender index's own
		const pictures = written.flatMap(markdown => [
			...markdown.matchAll(/!\[([^\]]*)\]\(([^)]+)\)/g),
			...[...markdown.matchAll(/<img src="(?!https:)([^"]+)"(?: alt="([^"]*)")?/g)].map(([tag, path, says]) => [tag, says, path]),
		]);
		const named = pictures.map(([, , path]) => path.replace(/^(\.\.\/)+/, ''));
		const kept = ['screenshots', 'site/pictures'].flatMap(folder =>
			readdirSync(join(root, folder)).map(name => `${folder}/${name}`),
		);

		expect(pictures.filter(([, says]) => !says)).toEqual([]);
		expect(kept.filter(path => !named.includes(path.replace(/^site\//, '')))).toEqual([]);
	});
});
