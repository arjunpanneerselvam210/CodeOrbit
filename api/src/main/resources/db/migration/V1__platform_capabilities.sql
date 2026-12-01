CREATE TABLE platform_capability (
    slug text PRIMARY KEY,
    display_name text NOT NULL UNIQUE,
    availability text NOT NULL CHECK (availability IN ('UNAVAILABLE', 'PLANNED')),
    detail text NOT NULL,
    display_order smallint NOT NULL UNIQUE CHECK (display_order > 0)
);

INSERT INTO platform_capability (slug, display_name, availability, detail, display_order) VALUES
    ('leetcode', 'LeetCode', 'UNAVAILABLE', 'Public profiles can be viewed on LeetCode. Automated imports and submission capture require a permitted access method.', 1),
    ('geeksforgeeks', 'GeeksforGeeks', 'UNAVAILABLE', 'Practice and Problem of the Day are visible on GeeksforGeeks. Automated imports and submission capture require a permitted access method.', 2),
    ('codeforces', 'Codeforces', 'PLANNED', 'The official public API documents ratings and submission history. CodeOrbit sync is planned.', 3),
    ('codechef', 'CodeChef', 'UNAVAILABLE', 'CodeChef displays practice activity on its site. A supported integration source is unverified.', 4),
    ('hackerrank', 'HackerRank', 'UNAVAILABLE', 'The documented enterprise API serves HackerRank for Work. Community practice import is unverified.', 5);
