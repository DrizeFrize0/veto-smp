# Restoring a backup

Do a test restore **before launch** (week 2 of the plan). A backup you've never restored is a guess.

```bash
export RESTIC_REPOSITORY=sftp:pi@vetopi:/srv/backups/vetosmp
export RESTIC_PASSWORD_FILE=~/.restic-pass

restic snapshots                         # list backups
restic restore latest --target /tmp/restore-test
ls /tmp/restore-test/home/ubuntu/vetosmp/world   # should contain region/, level.dat, etc.
```

Real restore after a disaster:

1. `sudo systemctl stop vetosmp`
2. Move the broken folder away: `mv ~/vetosmp ~/vetosmp-broken`
3. `restic restore <snapshot-id> --target /` (puts files back at `/home/ubuntu/vetosmp`)
4. `sudo systemctl start vetosmp`, log in and check spawn, a claim and a shop.
5. Tell players in Discord how far back the restore went.

Moving to a new VM (for example Hetzner if Oracle kills the account) is the same steps on the new machine.

## Restoring from the off-site copy (the disk or SD card itself died)

Set up once with `infra/backup/offsite-setup.sh` (bucket: Backblaze B2, S3 endpoint). Any Linux machine with restic works (a new VPS, the Pi, a laptop with WSL). You need two things that are **not on
the server**: the restic password (in jado's password manager) and the bucket key (in the cloud account).

```bash
export OFFSITE_REPOSITORY=s3:https://<endpoint>/<bucket>/vetosmp
export AWS_ACCESS_KEY_ID=...  AWS_SECRET_ACCESS_KEY=...
echo '<the restic password>' > ~/.restic-pass && chmod 600 ~/.restic-pass
restic -r "$OFFSITE_REPOSITORY" --password-file ~/.restic-pass snapshots
restic -r "$OFFSITE_REPOSITORY" --password-file ~/.restic-pass restore latest --target /
```

Lose the password and every backup is unreadable, by design. That's why it lives off the server.
