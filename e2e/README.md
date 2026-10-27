# e2e

The Android stand-in for the Playwright suite the replica-test skill describes.

- `app/src/androidTest/java/com/example/smsclone/e2e/` holds one Compose spec per flow (F01, F02, F03/F04, F05, F07, F08, F09, F10, F12) plus an accessibility pass. Selectors are roles and labels only: content descriptions on icon buttons, `Role.Tab` for chips, `Role.RadioButton` in sheets, the thread row's description. `Harness.assertClickablesLabelled` is the axe stand-in: every clickable must carry a label.
- `run.sh` builds, installs both APKs, re-grants the SMS role (a reinstall drops it), runs the specs with `am instrument` (not `connectedAndroidTest`, which reinstalls and loses the role), then delivers real SMS through the emulator radio and checks notifications, the provider and the crash log from outside the process.

```bash
e2e/run.sh            # full run; SKIP_BUILD=1 e2e/run.sh reuses the last build
cat e2e/out/summary.txt
```

Needs the `smsorg` emulator running. Results go in `replica/test-plan.md` and bugs in `replica/bugs.md`.
