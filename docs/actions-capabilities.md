# Actions: touch recording and playback

Actions records the fingers you put on a touchscreen, then replays them into a game. It is not a
macro of taps: every sample keeps its finger, its position and its microsecond timestamp, and playback
injects Android's own multi-pointer `MotionEvent` stream.

> [!WARNING]
> Automating a game can break its terms of service and its anti-cheat. Use Actions only in games and
> modes where automation is allowed. GameCore cannot tell whether a game permits it, and the app says so
> on every Actions screen rather than hiding the risk.

## What works, and what needs what

| Capability | Needs | What happens without it |
| :--- | :--- | :--- |
| Recording every finger | Shizuku | Recording is unavailable, with the reason. There is no partial "record one finger" mode pretending to be the feature. |
| True multi-finger playback | Shizuku | A sequence that needs two or more fingers down at once is refused. It is never turned into a row of sequential taps. |
| Single-finger playback | Shizuku **or** GameCore's accessibility service | Falls back to accessibility gestures for one pointer. Multi-finger sequences are still refused. |
| Ten floating triggers | Overlay permission | Trigger editing works; the buttons are not drawn over the game. |
| Volume-key bindings | Accessibility service or GameCore in front | A bound key is claimed only while the tracked game is in front. |

Shizuku is tried first everywhere. It is the only path that can read a touchscreen's kernel stream and
the only one that can hold several injected pointers down together. The accessibility service is a real
fallback for one pointer, labelled as such in the editor, the monitor and the diagnostics screen.

GameCore declares no new dangerous permission for Actions. Import and export use the system document
picker, so the app never receives a filesystem path it was not handed.

## Setting it up on any phone

1. **Install and start Shizuku.** Follow Shizuku's own instructions (wireless debugging on Android 11+,
   or a one-time ADB start). GameCore does not bundle or restart it.
2. Open **GameCore → Actions** and give Shizuku permission when it asks. The capability card turns
   *Privileged injection* and *Recording* to **Ready**.
3. If you want the single-finger fallback, enable **GameCore Actions playback** in Android's
   accessibility settings. The card shows **On** with the service's own description.
4. Open **Actions → Diagnostics**. Confirm that a touchscreen is listed with non-zero axis ranges and
   run the calibration test.

The capability card is a report, not a promise: it repeats what the controller measured on this device.
If a row says *Unavailable*, the sentence beside it names the missing piece.

## Recording

- Open the game you want to record, then start the recording from **Actions** or with a volume key.
- Every touchscreen finger is captured, including fingers that go down and lift while others stay down.
- **Pause** stops adding samples but keeps the stream and the sequence open.
- **Stop and save** writes the sequence to the local library. **Discard** throws the capture away.
- The floating **Actions** chip keeps Stop, Pause and the live point count within reach while the game
  is in front.
- A recording captures the display size, rotation and the touchscreen's raw axis ranges. Playback uses
  those facts to refuse, or to warn, when the display has changed.

A recording that begins while a finger is already down cannot invent the missing touch-down. The
planner drops those leading move samples, counts them, and says so; it does not synthesise a touch at
an unknown origin.

### Calibration

The kernel reports a panel's native axes; Android rotates them into the display. Most phones follow the
default. If the calibration test draws a line that does not follow your finger, change one switch at a
time in **Actions → Diagnostics → Axis correction** and test again:

- **Apply display rotation** — rotate the panel's axes into the current orientation (on by default).
- **Swap X and Y** — for a panel whose long axis is reported as X.
- **Flip X / Flip Y** — for a panel whose origin is the opposite corner.

The correction is stored on the device and applied to every **new** recording. Existing recordings keep
the coordinates they were captured with, so changing calibration never silently rewrites history.

## Editing a sequence

The editor works at stroke granularity: one finger's run from touch-down to lift.

- **Delete a stroke** or **delete a whole finger**.
- **Move a stroke** 100 ms earlier or later, or nudge it across the screen in small steps.
- **Re-time every stroke** 2× faster or 2× slower.
- **Stop after point** plays a prefix for testing; the planner releases anything the cut left held.
- **Repeat**: once, a fixed count, or a loop, with a delay between plays.
- **Only play in the recorded game** refuses to inject when another app, including GameCore itself, is
  in front.
- **Chain** plays other saved sequences after this one, once, in order. A chain never recurses and is
  capped at 16 links; the stored file format caps a chain at 32.

**Play preview** is the real playback engine injecting the draft, not a drawn animation. Because the
editor is in front when you press it, preview waits up to 15 seconds for the recorded game to come to
the front: press it, switch to the game, and playback starts there. GameCore never injects into itself,
and the wait can be cancelled from the banner at the top of the editor.

## Floating triggers and volume keys

Each game profile has ten trigger slots. Bind a sequence, give the button a label, size and opacity, and
choose whether it is drawn. Only a bound, visible trigger is shown over the game; an unbound trigger is
not a dead zone with no purpose. Drag a trigger over the game to place it; its position is stored as a
fraction of the usable overlay area and is restored after rotation.

A profile can bind **Volume Up** and **Volume Down** independently to:

| Binding | Effect |
| :--- | :--- |
| Nothing | The key is not claimed. |
| Start / stop recording | Starts a recording, or saves and stops the running one. |
| Pause / resume recording | Pauses or resumes the running recording. |
| Play a sequence | Plays the sequence bound to that key. |
| Stop Actions | Stops playback and saves a running recording. |

Precedence while a game is in front: a game profile's **point trigger** claims its key first, then
**Actions**, then GameCore's app-wide **Quick Trigger**. Binding a key in Actions does not change what
it does in other apps.

## Playback behaviour

- **Pause** is taken at a gesture boundary. A finger that is already down finishes its stroke before the
  engine holds, so a game never sees a finger frozen mid-drag.
- **Stop now** cancels immediately and releases every held pointer. A cut sequence also releases at the
  end of a normal pass.
- The monitor reports the backend actually used, the injected frame step, the iteration and how many
  pointers are down. A step is one injected frame, not one game frame.
- The foreground gate is checked before the first event. If the recorded game is no longer in front,
  playback fails with a sentence instead of injecting into whatever is on screen.
- A sequence recorded at a different aspect ratio is stretched to the current display, with a warning.
  The recording's own normalised coordinates are preserved.

## Files are untrusted input

Import reads a JSON document the user chose. Before it reaches Room it is limited to:

- **8 MB** of text, checked while reading so a huge file is never pulled into memory to be rejected.
- **200,000 points**, a **120-character** name, and a known format/version tag.
- Coordinates inside the display, non-negative times, pressure in `0..1`, finger ids below 32, a chain
  of at most 32 links, and a chain delay of at most one hour.
- A recomputed duration, so a file cannot claim a duration its samples do not have.

A file that fails any check is rejected with a short sentence. The editor still opens a stored sequence
that has problems and lists them, because refusing to show a recording is how someone loses the one
they were trying to repair; the planner independently refuses what it cannot inject.

## Limits

- Android injects at most **10** simultaneous pointers; Actions uses the same ceiling.
- A single frame cannot carry more than 10 pointers; the planner refuses rather than splitting it.
- The accessibility fallback is single-pointer only and refuses strokes the platform considers too long.
- Actions is designed for games that accept injected touches. Apps that reject non-physical input,
  secure windows, and some anti-cheat systems will ignore or block playback; GameCore reports the
  refusal it observed and does not claim the gesture landed.
- Recording requires a readable touchscreen event node. A device whose kernel does not expose one under
  Shizuku cannot record, and the diagnostics screen says so instead of offering a button that fails.

## Troubleshooting

| Symptom | Check |
| :--- | :--- |
| No touchscreen listed | Shizuku is running and GameCore has permission; open Diagnostics and refresh. |
| Recording starts but captures nothing | The selected device is the touchscreen, not a keyboard or sensor; the live point count stays 0 when touches do not reach that node. |
| The drawn path is sideways or mirrored | Run the calibration test and change one axis switch at a time. |
| Playback refuses a sequence | The capability card says whether privileged injection is ready; a multi-finger sequence needs Shizuku. |
| Playback injects nothing into the game | Confirm the tracked game is in front and, if **Only play in the recorded game** is on, that it is the recorded package. |
| A volume key does nothing | Check the game's point trigger, the Actions binding, and the app-wide Quick Trigger, in that order. |
