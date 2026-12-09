# CodeOrbit Chrome extension

## Install unpacked

1. Start the CodeOrbit backend and frontend and set `EXTENSION_ORIGIN` in the root `.env` to the installed extension's exact `chrome-extension://…` origin. The included public manifest key keeps the development ID stable.
2. Open `chrome://extensions`, enable **Developer mode**, select **Load unpacked**, and choose the `chrome-extension` directory.
3. Open the CodeOrbit popup and sign in. Follow the prompts after accepted submissions; GitHub credentials stay on the backend.
4. After changing the extension files, reload the extension on `chrome://extensions` and reload the platform page.

The website download points to the ZIP in the GitHub repository's `main` branch. When extension files change on `main`, the **Package browser extension** GitHub Actions workflow rebuilds and commits the archive. GitHub Actions must have permission to write to the repository, and branch rules must permit the workflow to push. Run `python3 scripts/package-extension.py` before committing to build it locally. Allow time for the workflow to finish before downloading an update. Chrome does not automatically update unpacked extensions: users must download and extract the new ZIP and reload the extension themselves.

## Production URLs

`utils/api.js` defines `BACKEND_URL` and `DASHBOARD_URL`; `content/common.js` also contains a GitHub settings link. Before deploying, change them to the HTTPS production origins, update `manifest.json` host permissions for the exact backend origin, and set the corresponding `EXTENSION_ORIGIN` and `FRONTEND_URL` on the server. Rebuild/reload and test the extension; do not include GitHub tokens in it. The development configuration points to localhost and the extension is not published.

## Platform limitations

- LeetCode and Codeforces: accepted submission detail pages are supported; layout and ownership selectors may change. Codeforces gym pages may restrict access.
- GeeksforGeeks and HackerRank: selected practice pages capture accepted code. Each was tested with one language and page; other editor layouts and languages remain unverified. CodeChef capture and GitHub sync were tested with a Java practice submission.
- If HackerRank accepts a submission but its editor does not expose the code, CodeOrbit can ask you to paste the accepted code. This fallback has automated coverage and requires a live test after the extension is reloaded.
- Capture and GitHub sync require an active CodeOrbit session, a configured backend, and a working GitHub connection. Imported history without source cannot be pushed. Use a test repository before relying on changes.
- New syncs use `Platform/problem-slug/problem-slug-MM-DD-YYYY-HH-mm-ss.ext` with UTC timestamps. CodeOrbit retrieves available platform questions for `README.md`, and adds available LeetCode numbers to folder names. Retrieval is best effort; when a statement is unavailable, the README links to the problem instead. Existing GitHub files are not moved.

Run `npm test` in this directory for the extension checks. See the root README for GitHub and backend setup.
