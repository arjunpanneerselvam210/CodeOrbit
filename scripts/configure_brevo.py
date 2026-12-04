#!/usr/bin/env python3
"""Save Brevo email settings locally without echoing the API key."""
import getpass
import os
import pathlib
import re
import tempfile

root = pathlib.Path(__file__).resolve().parent.parent
path = root / '.env'
if not path.is_file():
    raise SystemExit('The project .env file was not found.')
key = getpass.getpass('Paste the Brevo API key (input is hidden), then press Enter: ').strip()
if not re.fullmatch(r'xkeysib-[A-Za-z0-9_-]+', key):
    raise SystemExit('That does not look like a Brevo API key. No changes were saved.')
sender = input('Verified sender email [code.orbit.test@gmail.com]: ').strip() or 'code.orbit.test@gmail.com'
if not re.fullmatch(r'[A-Za-z0-9.!#$%&\x27*+/=?^_`{|}~-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}', sender):
    raise SystemExit('Enter a valid sender email address. No changes were saved.')
updates = {'RESET_DELIVERY': 'brevo', 'RESET_MAIL_FROM': sender, 'BREVO_API_KEY': key}
lines = path.read_text().splitlines()
output = []
for line in lines:
    name = line.partition('=')[0].strip()
    if name in updates:
        continue
    output.append(line)
output.extend(f'{name}={value}' for name, value in updates.items())
fd, name = tempfile.mkstemp(prefix='.env-brevo-', dir=root, text=True)
try:
    os.fchmod(fd, 0o600)
    with os.fdopen(fd, 'w') as handle:
        handle.write('\n'.join(output) + '\n')
    os.replace(name, path)
except BaseException:
    if os.path.exists(name):
        os.unlink(name)
    raise
print('Brevo settings saved to the local .env file.')
