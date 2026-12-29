/** Fills in the settings page's search box: the settings that have every word typed, and the tabs that have any. */
export const finder = () => {
	const holder = document.getElementById('find');

	if (!holder) return;

	const input = document.createElement('input');
	const said = document.createElement('p');

	input.type = 'search';
	input.placeholder = 'fog, border, kills to win...';
	input.setAttribute('aria-label', 'Find a setting');
	said.setAttribute('role', 'status');
	holder.append(input, said);

	// Each heading with what is under it, up to the next heading as high or higher
	const under = (heading, stop) => {
		const elems = [];

		for (let next = heading.nextElementSibling; next && !next.matches(stop); next = next.nextElementSibling)
			elems.push(next);

		return elems;
	};
	const page = holder.parentElement;
	const settings = [...page.querySelectorAll('h3')].map(heading => {
		const elems = [heading, ...under(heading, 'h2, h3, hr')];

		return { elems, text: elems.map(({ textContent }) => textContent.toLowerCase()).join(' ') };
	});
	const tabs = [...page.querySelectorAll('h2')].map(heading => ({
		elems: [heading, ...under(heading, 'h2, h3, hr')],
		settings: settings.filter(({ elems }) => under(heading, 'h2, hr').includes(elems[0])),
	}));
	// What the page says about itself gives way too, or on a phone it is all there is to see
	const intro = under(holder, 'h2');
	const show = (elems, shown) => elems.forEach(elem => (elem.hidden = !shown));

	const find = () => {
		const words = input.value.toLowerCase().split(/\s+/).filter(Boolean);
		const found = settings.filter(({ text }) => words.every(word => text.includes(word)));

		settings.forEach(setting => show(setting.elems, found.includes(setting)));
		tabs.forEach(tab => {
			const any = tab.settings.some(setting => found.includes(setting));

			// Searching, a tab is only its name over what was found in it
			show(tab.elems, !words.length);
			tab.elems[0].hidden = words.length > 0 && !any;
		});
		show(intro, !words.length);
		said.textContent = !words.length ? '' : found.length === 1 ? '1 setting' : `${found.length || 'No'} settings`;
	};

	input.addEventListener('input', find);

	// A link to a setting the search has hidden still goes there
	window.addEventListener('hashchange', () => {
		const target = document.getElementById(decodeURIComponent(window.location.hash.slice(1)));

		if (!target?.hidden) return;

		input.value = '';
		find();
		target.scrollIntoView();
	});
};
