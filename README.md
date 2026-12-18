# TuningLab

Practice tuning a flywheel, an elevator and an arm with Phoenix Tuner X. No robot needed.

The motors are simulated Talon FXs running CTRE's firmware simulation, so Tuner treats them like real ones. WPILib's sim classes provide the physics.

## Start

1. Run **WPILib: Simulate Robot Code** in VS Code, or `gradlew run`.
2. In the Sim GUI, click **Enable**. The Tuning opmode is already selected.
3. In Phoenix Tuner X, set the address to `localhost`.
4. Open **Signal & Control**, add a leader and tune it.

| Mechanism | Leader | Follower | Tuner units | Control |
| --- | --- | --- | --- | --- |
| Flywheel | 10 | 11 | wheel rotations per second | Velocity |
| Elevator | 20 | 21 | drum rotations, 0 to 7.9 (14 cm each) | Position or Motion Magic |
| Arm | 30 | none | arm rotations, 0 is horizontal, 0.25 is up | Position or Motion Magic |

Command the leader. The follower copies it.

## Nudge

Get the mechanism holding a setpoint, then press **Run** on a nudge button. The push gets harder until one of these happens:

- **Motor hit its current limit.** The loop is stiff enough to use everything the motor is allowed. Watch what happens on release: a clean return is good, and ringing means kP is too high or kD is too low.
- **It gave way.** The mechanism moved too far before the motor used its full current. kP is probably too low.
- **It started shaking.** The push set off an oscillation. kP is probably too high.
- **Already moving.** It wasn't holding still before the push. If it never settles, kP is too high.
- **Can't push any harder.** It is against a hard stop, or the current limit is more than a person can overpower.

## New mechanisms

Press **Run** on **New flywheel**, **New elevator** or **New arm** to get a random one to tune. The button shows its gear ratio and size, as a team would know from CAD. Friction and gear slop are hidden.

Every new mechanism starts with its gains at zero. **Refresh configs in Tuner before you change anything.** Otherwise Tuner may write back the old gains and gear ratio. If the gear ratio is wrong, the nudge buttons say so.

Restart the code to get the original mechanisms back.

## Keeping your gains

Restarting the code resets the gains to zero, because code applies its own configs at boot. Like on a real robot, copy gains that work into the `Slot0` lines in `src/main/java/first/robot/mechanisms`.

## Videos

Screen-record a full flywheel pass (no mic) into `studio/public/raw/flywheel.mp4`, then `cd studio && npm run dev` for the teleprompter and auto-cut. See [studio/README.md](studio/README.md).

## Development

- `gradlew test` runs the quick tests.
- `gradlew integrationTest` runs low, good and high kP through the firmware simulation. It takes about two and a half minutes. Close the simulator first. It contains working gains, so it is also the answer key.
- Delete the `simgui*.json` files in the project root to reset the Sim GUI layout.
