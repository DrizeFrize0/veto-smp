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
