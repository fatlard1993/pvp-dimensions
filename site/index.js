import { docsPage } from '@vanilla-bean/components/app/docsPage';

import { finder } from './finder';
import icon from './favicon.svg';

// While the page is still in the document: docsPage takes it out, and puts it back once the window has loaded
finder();
docsPage({ icon });
