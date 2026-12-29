// The settings page's text, from settings.json, which the running mod wrote (shots/take facts)

const code = value => `\`${value}\``;

// A list's rows are written once, as row N of it
const named = key => key.replace(/\.0(?=\.|$)/, '.N');
const label = ({ key, label }) => (named(key) === key ? label : label.replace(/ \d+/, ''));

const number = (stops, refused = []) => {
	// What a number is called is worth saying only where it isn't the number again: 0 for never, 60 for an hour
	const steps = stops.map(([value, words]) => (new RegExp(`\\b${value}\\b`).test(words) && !/[()]/.test(words) ? value : `${value} (${words})`));

	const values = stops.map(([value]) => value);
	const only = refused.length ? ` The command refuses ${refused.join(', ')}: set those in the editor.` : '';

	return `a whole number, ${Math.min(...values)} to ${Math.max(...values)}. The editor steps through ${steps.join(', ')}.${only}`;
};

const takes = {
	toggle: ({ file }) =>
		`${code('on')} or ${code('off')}${file[0] === 'rules' ? '' : `; ${code('true')} or ${code('false')} in a file`}.`,
	number: ({ stops, refused }) => number(stops, refused),
	choice: ({ choices, options }) =>
		choices === 0
			? 'one the server has, which the command offers as you type.'
			: options
			? `${options.map(([value, words]) => (value === '' ? `nothing (${words})` : `${code(value)} (${words})`)).join(', ')}.`
			: `one of ${choices}, which the command offers as you type.`,
	text: ({ longest }) => `words, up to ${longest} letters.`,
	blockref: () => `a block's id, like ${code('minecraft:stone')}, or the block in your hand.`,
	items: ({ key }) => `items, out of your own hands: ${code(`/pvp preset items <preset> ${named(key)}`)}.`,
	grid: ({ choices, cells }) =>
		cells.length
			? `any of ${cells.map(code).join(', ')}, each clicked on or off.`
			: `any of ${choices} pictures, each clicked to step it on. The command offers them as you type.`,
	action: ({ key }) => `a button, or ${code(`/pvp preset do <preset> ${named(key)}`)}.`,
};

const starts = ({ kind, starts, default: value, left_out: leftOut }) => {
	if (kind === 'action') return [];

	const words = starts || 'empty';
	const said = value === undefined || value === '' || String(value) === words || (kind === 'choice' && typeof value === 'boolean') ? words : `${code(value)} (${words})`;

	return [
		`- **Starts as** ${said}${leftOut === undefined ? '' : `. A hand-written file that leaves it out gets ${code(leftOut)}`}`,
	];
};

const shows = ({ shows }) => {
	if (!shows) return [];

	const change = ([name, values]) => `${name}: ${values.join(' or ')}`;
	const steps = shows.map((step, index) =>
		index === shows.length - 1 ? step.map(change).join('; or ') : change(step),
	);

	return [`- **Appears with** ${steps.join(', then ')}`];
};

const inFile = ({ key, file, kind, starts, default: value, options }) => {
	// A choice of two that the file keeps as true or false
	if (kind === 'choice' && typeof value === 'boolean') {
		return [`- **In a file** ${options.map(([, words]) => `${code((words === starts) === value)} (${words})`).join(' or ')}`];
	}
	if (!file.length || file[0] === key) return [];
	if (file[0] === 'rules') return [`- **In a file** its id in the list ${code('rules')}, when it is on`];

	return [`- **In a file** ${file.map(code).join(' and ')}`];
};

const entry = setting => {
	const { key, help, kind } = setting;
	const name = label(setting);
	const about = [name && `**${name}**`, help].filter(Boolean).join('. ');

	return [
		`### ${code(named(key))}`,
		'',
		...(about ? [`${about.replace(/[.?!]?$/, end => end || '.')}`, ''] : []),
		`- **Takes** ${takes[kind](setting)}`,
		...starts(setting),
		...shows(setting),
		...inFile(setting),
		'',
	].join('\n');
};

const anchor = key => named(key).toLowerCase().replaceAll('.', '');

/**
 * A page's text with each `<!-- SETTINGS: Tab -->` line replaced by that tab's settings, a heading each, after a list
 * of links to them.
 * @param {string} markdown - The page's text
 * @param {object} facts - settings.json
 * @returns {string} The page whole
 */
export const withSettings = (markdown, { settings }) =>
	markdown.replace(/^<!-- SETTINGS: (.+) -->$/gm, (match, tab) => {
		const mine = settings.filter(setting => setting.tab === tab);

		if (!mine.length) throw new Error(`settings.json has no tab "${tab}"`);

		return [mine.map(({ key }) => `[${code(named(key))}](#${anchor(key)})`).join(' '), '', ...mine.map(entry)].join(
			'\n',
		);
	});
