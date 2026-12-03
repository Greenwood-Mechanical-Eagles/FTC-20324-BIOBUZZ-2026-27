# Flywheel stops ~400 RPM short, then crawls up: diagnosis, live knobs, and what I am not sure about

**Reported 2026-12-02 by the students:** the flywheel climbs to roughly 400 RPM below
target, parks there, then creeps up very slowly.

**Short answer:** 400 is almost certainly not a coincidence. `Launcher.BOOST_WINDOW_RPM`
is 400, and that constant is exactly where the code stops using full power and hands the
wheel over to the Control Hub's speed controller. The wheel is parking on the handoff
threshold, not on a speed limit.

**Status of this work:** code changed, compiles clean, **nothing committed**. The knobs
below all default to the current behavior, so deploying this does not change how the robot
shoots until somebody turns a knob. Read "Will this work as is?" at the bottom before
believing any of it.

---

## Why the handoff is the suspect

`Launcher.update()`:

```java
boolean wantBoost = targetRpm > 0 && currentRpm < targetRpm - BOOST_WINDOW_RPM;  // 400
```

Below `target − 400` the motor runs `RUN_WITHOUT_ENCODER` at `setPower(1.0)`. At
`target − 400` it switches to `RUN_USING_ENCODER` and `setVelocity(...)`, and commanded
power drops from 100% to whatever the F term asks for.

With `F = 16.0` and the 2800 RPM `WALL` preset:

```
2800 RPM = 1307 ticks/sec          (28 ticks/rev)
output   = F x ticks/sec = 16 x 1307 = 20,907  of  32,767  =  64% power
```

So the wheel goes from 100% power to 64% power the instant it crosses `target − 400`. If
64% does not hold 2800 RPM on the real robot, the wheel sags back below the threshold,
boost switches on, shoves it up, boost switches off, and it sags again. **The wheel
limit-cycles on the threshold.** Nothing in the loop is holding the target; the boundary is
holding the wheel.

### Why it then crawls instead of recovering

The only term that can close a steady-state gap here is I, and two things cripple it:

| | |
|---|---|
| **I is about 10x too small** | It was hardcoded as `P / 10.0` = **0.175**. The usual REV recipe is `F = 32767 / max_ticks_per_sec`, `P = 0.1 x F`, `I = 0.1 x F`, which is about **1.6** here. |
| **The I term keeps getting wiped** | The boost test had no deadband, so at the boundary the mode flips every few loops. Each flip is a `setMode()` plus a fresh PIDF write, and both throw away the integral the hub had built up. It restarts its slow climb from zero, over and over. |

P cannot rescue this. `P = 1.75` against a 400 RPM miss (187 ticks/sec) gives
`1.75 x 187 = 327` of 32,767 — **1% extra power, worth about 45 RPM**. That is why a 400
RPM gap does not close on its own.

---

## Experiment 0 — do this one first, it costs 2 minutes

**Spin up to `LINE` (2600), then to `CORNER` (3500). Write down where each one parks.**

| What you see | What it means |
|---|---|
| Short by ~400 **both times** (2200 and 3100) | The shortfall tracks the target, so it is the boost threshold. Everything in this document applies. Go to Gate 3b. |
| Parks at the **same absolute RPM** both times | It is a **hard ceiling**, and the boost threshold is innocent. Causes: the motor genuinely cannot spin faster under this load/voltage, **or** the motor type in the Driver Station config is wrong — `setVelocity()` is silently clipped to the configured type's max ticks/sec, and a motor configured as "REV Core Hex" instead of "REV HD Hex" clips at roughly 1100 RPM no matter what you ask for. **Check the motor type on `outtakeMotor` in the config, not just its name.** |

This single test splits the diagnosis in half, and it is the one I would most regret
skipping. Gate 0 in TESTPLAN checks config *names*; it does not check motor *types*.

---

## The knobs you can turn tomorrow, no rebuild

All live in the dashboard at `http://192.168.43.1:8080/dash` while `1 - Official Drive`
runs. **Every one defaults to today's behavior**, so any change you see was caused by the
knob you moved.

| Knob | Default | What it does |
|---|---|---|
| `Launcher.I` | `0.175` | Was buried as `P / 10.0`. Now its own constant and pushed to the motor the loop after you edit it. **Try 1.6.** This is the one I would bet on. |
| `Launcher.P`, `Launcher.F` | `1.75`, `16.0` | These now actually reach the motor when edited (see below). |
| `Launcher.BOOST_HYSTERESIS_RPM` | `0` | Deadband on leaving boost. Boost stops at `target − 400` but will not restart until `target − 600`. `0` is the old chattering behavior. **Try 200.** |
| `Launcher.BOOST_WINDOW_RPM` | `400` | Already was live. `99999` turns boost off entirely — pure speed controller from a standstill, which tells you what the controller can do unaided. `100` is the brute-force fix. |
| `ShotPreset.LINE_RPM` / `WALL_RPM` / `CORNER_RPM` / `AUTO_START_RPM` | 2600 / 2800 / 3500 / 2900 | New. The shot speeds, live. |

New telemetry: **`Error`**, **`Boosting`**, **`Boost flips`**, **`Shot`**, **`PIDF in
use`**, **`Battery`**.

**Graph `Error` and `Boosting`.** `Boost flips` is the money number: if it keeps counting
up while the wheel sits 400 short, the wheel is bouncing on the threshold rather than
holding a speed. That turns the diagnosis from an argument into a number on screen.

The six-step one-knob-at-a-time sequence is written up as **Gate 3b** in
`TeamCode/TESTPLAN.md`, including putting every knob back and confirming the bug returns
before anything gets typed into the file.

### Protocol note that will otherwise waste twenty minutes

Writing PIDF coefficients resets the hub's I term. So after editing `P`, `I` or `F`:
**press X to stop the wheel, then B to spin it up again, and judge that clean run.** Judging
the wheel while you are still typing new values means you are watching an integral that
keeps restarting. (This is also why the code only pushes coefficients when a value actually
changed, never every loop.)

---

## What I changed

| File | Change |
|---|---|
| `common/subsystems/Launcher.java` | `I` split out of `P / 10.0` into its own `@Config` constant. P/I/F now pushed to the motor whenever they change (change-gated). Added `BOOST_HYSTERESIS_RPM` deadband, default `0`. Launcher now remembers the selected `ShotPreset` and re-reads it every loop, with the D-pad trim kept separately. Added the diagnostic telemetry. |
| `common/subsystems/ShotPreset.java` | Now `@Config`. Speeds moved from a `final` enum field to live statics (`WALL_RPM` etc.), read through a new `rpm()` method. Enum constants unchanged, so all 11 call sites still compile untouched. |
| `TeamCode/TESTPLAN.md` | New **Gate 3b** with the knob-by-knob sequence. Updated the dashboard table — the "`ShotPreset` cannot be dashboard-tuned" note and the "`P` and `F` land on the next spin-up" note were both true and are now stale. |

`./gradlew :TeamCode:compileDebugJavaWithJavac` passes with only the pre-existing warnings.

### Presets are live now

`Launcher` holds the selected preset rather than copying its number, so dragging
`WALL_RPM` **retargets a wheel that is already spinning**. You can hold the wheel at speed,
drag the number, and watch where the pollen land. No land-rebuild-redeploy cycle.

The D-pad +/-100 still works and stacks on top as a trim — telemetry reads
`Shot: WALL +100 trim`. Picking a new shot clears the trim, because the trim belonged to the
old shot. The trim is clamped rather than the total, so holding D-pad down does not bank a
huge negative that the next nudge up has to climb out of.

**The dashboard forgets everything on restart.** A number is not real until it is typed into
`ShotPreset.java` as the new default. Write them down at the field, commit them at home.

---

## Will this work as is?

Split into two questions, because they have different answers.

### Will the code run? Yes, with one thing to eyeball in the first minute.

It compiles, and the risky parts are small. The one thing I could not verify from here:

**`@Config` on an `enum`.** FTC Dashboard finds annotated classes and exposes their public
static non-final fields. Enum constants are `public static final`, so they get filtered out
and the four `_RPM` fields should be all that shows. I am fairly confident, not certain,
because I have not seen dashboard 0.6.0 reflect over an enum on hardware.

**Check:** does `ShotPreset` appear in the dashboard's config list next to `Launcher`? If it
does, you are fine. If it does not, the fallback is two minutes — move the four statics into
their own plain class and have `rpm()` read from it:

```java
@Config
public class ShotSpeeds {
    public static double LINE = 2600;
    public static double WALL = 2800;
    public static double CORNER = 3500;
    public static double AUTO_START = 2900;
}
```

then in `ShotPreset.rpm()` return `ShotSpeeds.WALL` instead of `WALL_RPM`, and drop
`@Config` from the enum. Nothing else changes. This needs a rebuild, so if the dashboard
list looks wrong, do it before you leave for the field.

Smaller things, none of them blocking:

- With a preset selected, the target is clamped to `MIN_ADJUST_RPM` (100). So setting
  `WALL_RPM = 0` in the dashboard holds 100 RPM rather than stopping the wheel. Use X to
  stop it.
- `BOOST_WINDOW_RPM = 100` will likely **overshoot**, and the wheel coasts (`FLOAT`), so
  overshoot bleeds off slowly and `READY` may take longer than you expect. `isAtSpeed()`
  uses an absolute tolerance, so overshoot counts as not-ready.

### Will it fix the flywheel? Probably, and the honest answer is that is what tomorrow is for.

What makes me think so: the shortfall matches `BOOST_WINDOW_RPM` exactly, the feedforward
arithmetic lands at 64% power right where the handoff happens, P is demonstrably too weak
to cover that gap, I is about 10x below the standard recipe, and "creeps up very slowly" is
exactly what a repeatedly-reset integral looks like. That is a coherent mechanism that
predicts all three symptoms, not just one.

What would make me wrong:

1. **The wheel genuinely cannot reach the target** — flat battery, slipping belt,
   over-geared wheel, hot motor. Then no PIDF value fixes anything. Detect it with the
   full-power test in Gate 3 step 2 (hold A in the PIDF Tuner, read `Suggested F`) and the
   new `Battery` reading. `F = 16` is a *claim* that the wheel maxes out at 4388 RPM; if the
   robot measures slower than that, F is asking for too little power at every target and
   that is a separate real bug.
2. **A hard ceiling, not a threshold** — the wrong motor type in the config clipping
   `setVelocity`. That is Experiment 0 above.
3. The chatter is real but **not** what is costing the RPM, and the gap is pure feedforward
   shortfall. Then `BOOST_HYSTERESIS_RPM` does nothing visible and `I` or `F` is the whole
   fix. Fine — the knobs still find it, and you will have learned which term mattered.

In all three cases the knobs tell you which world you are in within half an hour, which is
the actual deliverable here. **I deliberately did not change the defaults**, so this deploy
cannot make the robot shoot worse than it does today. Turn one knob, write down what
happened, put it back.

---

## Not changed, on purpose

- **`competition/teleop/BackupPlainDrive.java`** carries its own copy of this logic
  (`LAUNCHER_P`, `LAUNCHER_P / 10.0`, the same 400 threshold) and has the identical bug.
  It is the known-good meet fallback, so I left it alone. Say the word and I will port it.
- **`tools/FlywheelPIDFTuner.java`** still hardcodes `I = p / 10.0`, so the **I experiment
  has to run through `Official Drive` plus the dashboard**, not the tuner. Its D-pad is
  fully assigned already (F up/down, P left/right), so making I adjustable there needs a
  mode-cycle button rather than a one-liner. The tuner is still the right tool for the
  full-power test and `Suggested F`.
- **`archive/`** copies of the shooter logic.

## Loose end from the dashboard side-quest

The "dashboard edits were not changing things" problem was the dependency conflict, as
Travis found. Separately and additionally true: `P` and `F` were only written to the motor
in the constructor and on a boost exit, so edits to those two genuinely could not reach a
wheel already at speed. Both things were real. The second one is fixed here.
