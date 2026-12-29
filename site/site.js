import { join, posix } from 'node:path';

import { withSettings } from './settings';

const ROOT = join(import.meta.dir, '..');

const INDEX = 'https://fatlard1993.github.io/ender-index/mod/github/fatlard1993/pvp-dimensions';

// What ends every page: the way to the front page of the sites beside this one
const MORE = '\n\n---\n\n[More from fatlard1993](https://fatlard1993.github.io/)\n';

const HEADING = /^(#+) (.+)$/;

/**
 * A section of a markdown file, by its heading and without it: to the next heading as high, or higher.
 * @param {string} markdown - The file's text
 * @param {string} title - The heading, without its marks
 * @returns {string} The section's text
 */
export const sectionOf = (markdown, title) => {
	const lines = markdown.split('\n');
	let fenced = false;
	let depth;
	let start;

	for (const [index, line] of lines.entries()) {
		if (line.startsWith('```')) fenced = !fenced;

		const [, marks, text] = (!fenced && HEADING.exec(line)) || [];

		if (!marks) continue;
		if (start !== undefined && marks.length <= depth) return lines.slice(start, index).join('\n').trim();
		if (start === undefined && text === title) {
			depth = marks.length;
			start = index + 1;
		}
	}

	if (start === undefined) throw new Error(`README.md has no section "${title}"`);

	return lines.slice(start).join('\n').trim();
};

/**
 * A page's text with each `<!-- README: Title -->` line replaced by that section of the README, so what both say is
 * written once. Its links are turned to work from where the page is.
 * @param {string} source - The page's path in the repository
 * @param {string} markdown - The page's text
 * @param {string} readme - The README's
 * @returns {string} The page whole
 */
export const withReadme = (source, markdown, readme) => {
	const up = posix.relative(posix.dirname(source), '.');

	return markdown.replace(/^<!-- README: (.+) -->$/gm, (match, title) =>
		sectionOf(readme, title).replace(/\]\((?![a-z]+:|#)/g, `](${up}/`),
	);
};

/**
 * A page's text as the site shows it.
 * @param {string} source - Its path in the repository
 * @returns {Promise<string>} The markdown
 */
export const read = async source => {
	const [markdown, readme, settings] = await Promise.all(
		[source, 'README.md', 'site/settings.json'].map(path => Bun.file(join(ROOT, path)).text()),
	);

	return `${withSettings(withReadme(source, markdown, readme), JSON.parse(settings))}${MORE}`;
};

/** This repository as a docs site: what the library's buildSite needs to know about it, its pages grouped by reader. */
export const site = {
	name: 'PvP Dimensions',
	title: 'PvP Dimensions: arenas on demand, each on fresh ground',
	repository: 'https://github.com/fatlard1993/pvp-dimensions',
	address: 'https://fatlard1993.github.io/pvp-dimensions/',
	preview: 'screenshots/arena.jpg',
	groups: [
		{
			title: 'PvP Dimensions',
			pages: [
				{
					source: 'site/pages/home.md',
					route: '',
					title: 'What there is to play',
					links: [
						{ text: 'Start a game', href: 'starting/' },
						{ text: 'Get it on ender index', href: INDEX },
					],
				},
			],
		},
		{
			title: 'For players',
			pages: [
				{ source: 'site/pages/starting.md', route: 'starting/', title: 'Starting and joining' },
				{ source: 'docs/games.md', title: 'Every game' },
				{ source: 'docs/playing.md' },
				{ source: 'docs/demos.md' },
			],
		},
		{
			title: 'Making your own arena',
			pages: [
				{ source: 'site/pages/first-preset.md', route: 'first-preset/', title: 'Your first preset' },
				{ source: 'site/pages/settings.md', route: 'settings/', title: 'Find a setting' },
				{ source: 'docs/presets.md', title: 'The editor' },
				{ source: 'docs/preset-game.md', title: 'The Game tab' },
				{ source: 'docs/preset-players.md', title: 'The Players tab' },
				{ source: 'docs/preset-arena.md', title: 'The Arena tab' },
				{ source: 'docs/preset-timeline.md', title: 'The Timeline tab' },
				{ source: 'docs/preset-gear.md', title: 'The Gear tab' },
			],
		},
		{
			title: 'For server owners',
			pages: [
				{ source: 'site/pages/server-owners.md', route: 'server-owners/', title: 'Running it on a server' },
				{ source: 'docs/commands.md' },
				{ source: 'docs/server.md', title: 'Arena ground and preset files' },
			],
		},
		{
			title: 'For mod makers',
			pages: [
				{ source: 'docs/extending.md', title: 'Adding a game from your mod' },
				{ source: 'DEVELOPMENT.md', route: 'development/', title: 'Working on this mod' },
			],
		},
	],
};
