# Social profile verification

Phase 9 browser testing covered representative privacy combinations; every section was also checked by backend tests. Legacy visibility columns remain for migration compatibility. Friends sorting is global and paginated.

# Known limitations

- HackerRank verification checks the public profile name or bio and passed a live ownership check. Badge progress shows HackerRank-reported solved counts per badge without aggregating overlapping badges; a trustworthy overall historical solved total remains unavailable. A C++ accepted submission was previously captured and pushed to GitHub in a live test.
- CodeChef integration is retired; existing history and connections remain available for review or disconnection. The rebuilt platform page was checked live.
- LeetCode and GeeksforGeeks use unofficial endpoints that can change or rate-limit requests. GeeksforGeeks difficulty counts are shown only when the groups reconcile with its total.
- Codeforces public API history can differ from its profile counter. The public import reads up to the newest 10,000 submissions without source code. A separate signed-in browser import handles one visible history page at a time, including gym submissions, without source code. All three pages of the connected account were imported and its 40 tracked solves matched its profile count during the live check.
- Browser-extension integrations depend on changing website pages and have only been tested live with selected pages and languages. Reloading the unpacked extension is required after changes.
- Public GitHub solution links fail closed when the GitHub API cannot confirm repository visibility; API rate limits may hide them. Private repositories are never intentionally exposed by that feature.
- Password reset supports SMTP or Brevo's HTTPS email API when configured, and defaults to development log links. Brevo delivery was confirmed in the account holder's inbox; completing a password change was not tested. The verified Gmail sender was rewritten by Brevo, and an authenticated custom domain would improve sender identity and deliverability.
- Push delivery and scheduled reminders depend on the backend running, browser subscription, permission and push-provider availability. The scheduled job was verified running automatically with a disposable account and simulated push gateway; a full scheduled reminder delivered to a real desktop remains unverified.
- No AWS deployment or Chrome Web Store publication is included.
