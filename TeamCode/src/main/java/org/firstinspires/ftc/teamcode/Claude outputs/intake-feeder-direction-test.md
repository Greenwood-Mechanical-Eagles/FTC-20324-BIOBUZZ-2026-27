# Intake and feeder running backwards: what to change and how to prove it

> **Update (follow-up from the team):** only the **bumpers** are swapped. The triggers are fine. That points to **`Launcher.FEED_POWER` only**, and `Intake.IN_SIGN = 1.0` is probably already correct. Still run Test A once to confirm, but expect it to pass without changing anything. The "intake spits out" report is most likely about the **feeder servo** (`outtakeServo`, next to the flywheel), which the bumpers drive. The floor intake motor is on the triggers.

**Reported in Official Drive:** the gamepad 2 bumpers act swapped, and the "intake" (most likely the feeder) spits pollen out when it should push it in.

**Short answer:** the buttons are wired correctly in the code. Two direction signs are backwards, and each one flips its pair of buttons together, which makes the buttons *feel* swapped:

| Variable | File | Now | Controls | Probably should be |
|---|---|---|---|---|
| `Intake.IN_SIGN` | `common/subsystems/Intake.java` line 54 | `1.0` | left trigger (in) and right trigger (out), plus the intake while firing | `1.0`, leave it alone (triggers reported fine) |
| `Launcher.FEED_POWER` | `common/subsystems/Launcher.java` line 80 | `-1.0` | left bumper (fire) and right bumper (clear jam) | `1.0` |

Both values are `public static` inside `@Config` classes, so you can flip them **live from FTC Dashboard** without rebuilding. Test first, then commit only what the robot proves.

---

## Why I think these two are the cause

### 1. The values have been flipped back and forth before

| When | Feeder sign that loads pollen | Intake sign that pulls in | Source |
|---|---|---|---|
| Meet TeleOp (`archive/RapidFireDrive.java.txt`) | `+1.0`, commented "tested on robot" | `-1.0`, commented "tested: +1 spit it out" | archived code |
| 2026-11-25 change (current code) | `-1.0`, "MEASURED ON THE ROBOT" | `+1.0`, "MEASURED ON THE ROBOT" | `Launcher`, `Intake`, `BackupPlainDrive` |
| Students, now | reports the current values are backwards | reports the current values are backwards | this bug report |

So the meet code, the 11-25 change and the students' report contradict each other. The students' report agrees with what the meet code used. Either the 11-25 check was misread, or something on the robot changed in between, such as the intake rebuilt or motor leads re-crimped with the polarity swapped. Ask the team whether any wiring or mechanism changed since the meet. If nothing did, the 11-25 change is the likely mistake.

### 2. Backwards signs explain the "swapped buttons" symptom

In `OfficialDrive`:

- **Triggers:** left trigger calls `intake.in()`, which sends `IN_SIGN`. Right trigger calls `intake.out()`, which sends `-IN_SIGN`. If `IN_SIGN` is wrong, the left trigger spits and the right trigger pulls in. That looks exactly like the triggers being swapped.
- **Bumpers:** left bumper (fire) sends `FEED_POWER`. Right bumper (clear jam) sends `-FEED_POWER`. If `FEED_POWER` is wrong, the right bumper loads the flywheel and the left bumper pushes pollen away.

**How to tell a wrong sign from truly swapped buttons:** the left bumper only feeds once the flywheel is **at speed**, while the right bumper runs **any time**, even with the flywheel off. If the right bumper pushes pollen toward the flywheel while the flywheel is **off**, that confirms a wrong sign. Truly swapped buttons would make the right bumper wait for speed.

### 3. The same two signs break Auto

Auto shoots through `RobotCommands.fire()`. While the launcher is feeding, it runs the feeder with `FEED_POWER` and calls `robot.intake.in()`. With both signs backwards, Auto pushes its preload **away** from the flywheel, so:

- telemetry shows `Launcher: FIRING` but `Shots` stays **0**
- `fire()` never reaches `OPENING_SHOT_COUNT`, so Auto waits out the timeouts: up to 4 s of spin-up plus 9 s of volley, capped by the 14 s `SHOOT_DEADLINE_MS`. Then it parks.

If that matches what the students saw in Auto, these same two fixes cover it. Any remaining Auto problem, such as path or heading, is a separate issue.

---

## Agree on "correct" before testing

The comments show the last check was probably misread, so write the definitions down and have everyone use them:

- **Intake IN** = pollen moves from the floor **into** the robot, toward the feeder.
- **Feeder FEED** = pollen moves **toward the spinning flywheel**, so it gets launched.
- **Clear jam** = the opposite of FEED: pollen backs **away** from the flywheel.

Watch the pollen, not the motor or the wheel. "The roller spins clockwise" is how sign checks get misread.

---

## Test procedure

### Setup: change values live with FTC Dashboard

1. Connect a laptop to the robot's Wi-Fi.
2. Open `http://192.168.43.1:8080/dash`.
3. In the **Configuration** panel, expand `Intake` and `Launcher`. `IN_SIGN` and `FEED_POWER` are listed there.
4. Edit a value and press Enter. It takes effect on the next loop, even mid-OpMode, because both are read inside `update()`.

Notes:

- Dashboard changes **last until the Robot Controller app restarts**, and they carry across OpModes until then. This lets you fix TeleOp and then run Auto with the same values. After a restart or redeploy, the compiled values come back. Nothing is saved until you change the code.
- Run with the robot on a stand or blocks, and keep hands away from the flywheel.

### Test A: intake direction (the triggers)

**Optional independent check, done first:** run **Tools → Encoder Check** and hold **gamepad 1 left bumper**. This applies **+0.25 raw power** to `intakeMotor` without using any of our signs.
- Pollen or roller moves **in**: positive power means in, so `IN_SIGN = 1.0`.
- Pollen or roller moves **out**: `IN_SIGN = -1.0`.

**In Official Drive:**

1. Start **1 - Official Drive** and leave the flywheel off. Telemetry should show `Launcher: OFF`.
2. Place a pollen at the intake.
3. Hold **gamepad 2 left trigger**. Telemetry shows `Intake: in`. Expected: the pollen is pulled **in**.
4. If it spits out, set `Intake.IN_SIGN = -1` in Dashboard and repeat step 3.
5. Hold **right trigger**. Expected: the pollen is pushed **out**.

**Pass:** left trigger pulls in and right trigger pushes out, with the same `IN_SIGN` value. Write that value down.

### Test B: feeder direction (the bumpers)

1. Press **gamepad 2 X** to make sure the flywheel is **off**.
2. Hold **gamepad 2 right bumper** (clear jam, runs any time). Expected: the feeder moves pollen **away** from the flywheel.
   - If it moves pollen **toward** the flywheel, `FEED_POWER` is backwards. Set `Launcher.FEED_POWER = 1` in Dashboard and repeat.
3. With the flywheel still off, hold **left bumper**. Expected: **nothing happens**, because it waits for speed. If the feeder moves, report it, because that would mean something else is wrong.
4. Press **A** (LINE preset). Wait for `Launcher: READY` and the gamepad rumble.
5. Hold **left bumper**. Expected: pollen launches, `Launcher: FIRING`, and **`Shots` goes up by one per pollen**.

**Pass:** right bumper backs pollen off with the flywheel off, left bumper launches only once READY, and the `Shots` count matches what actually left. Write down the `FEED_POWER` value.

`Shots` staying at 0 while pollen clearly leaves is a shot-counting tuning problem (`SHOT_DIP_RPM`), not a direction problem. Note it separately.

### Test C: firing with the intake helping (Official Drive)

1. Load 2–3 pollen, spin up with **A**, wait for READY.
2. Hold **left bumper** only, with no triggers.

**Pass:** the intake runs **in** on its own while the feeder is feeding and pushes the next pollen up, and all of them launch. This checks that both signs work together.

### Test D: Auto, without restarting the app

1. Leave the Dashboard values from A and B in place. Do **not** restart the Robot Controller app.
2. Run **OfficialAutoRed** (or Blue) with the real preload.

**Pass:** `Shots` reaches `OPENING_SHOT_COUNT` within a few seconds of READY, then the robot drives to park. **Fail looks like:** `FIRING` with `Shots: 0` for about 10+ seconds, then it parks anyway.

If the robot fires fewer pollen than `OPENING_SHOT_COUNT` (default 3) because fewer are preloaded, it also waits out the timeout. Check that number against the real preload before blaming direction.

---

## What to commit once proven

If Test A passes unchanged, as the follow-up suggests, only the two `FEED_POWER` rows below change. Otherwise, commit the values the robot proved, in **all four** places. `BackupPlainDrive` has its own copies, and it should stay a working fallback:

| File | Line | Variable | Change to the value proven in |
|---|---|---|---|
| `common/subsystems/Intake.java` | 54 | `IN_SIGN` | Test A |
| `common/subsystems/Launcher.java` | 80 | `FEED_POWER` | Test B |
| `competition/teleop/BackupPlainDrive.java` | 64 | `INTAKE_FEED_POWER` | Test A (same value as `IN_SIGN`) |
| `competition/teleop/BackupPlainDrive.java` | 54 | `FEED_POWER` | Test B |

`BackupPlainDrive`'s values are `static final` and not on Dashboard, so it can only be checked after a rebuild. Repeat Tests A and B with it once after committing.

**Rewrite the comments above each value as well.** They currently say "MEASURED ON THE ROBOT 2026-11-25" with the opposite claim. Replace them with today's date, **who tested**, **which OpMode**, and **what was observed** (for example, "left trigger pulls pollen from the floor into the robot"). If this changes a third time, the next person can see exactly how it was checked.

The students' `RyderTeleOp` and `EthanTeleOp` go through `robot.intake` / `robot.launcher`, so they pick up the fix automatically.

---

## Smaller issues found while reading (not part of this fix)

- `ShootAndParkAuto.java`, comment on `OPENING_SHOT_COUNT`: says `VOLLEY_TIMEOUT_MS` is 4 s, but it is set to 9000 (9 s) in `RobotCommands`.
- `tools/EncoderCheck.java` header: says `Intake` uses a plain `DcMotor` and ignores the encoder. `Intake` now uses `DcMotorEx` and reads the encoder for stall protection.
