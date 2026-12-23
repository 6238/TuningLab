# TuningLab

Practice tuning an FRC **flywheel**, **elevator**, and **arm** with **Phoenix Tuner X**—no physical robot needed.

TuningLab runs simulated Talon FXs using CTRE's firmware simulation (so Phoenix Tuner X treats them like real hardware) backed by WPILib's physics simulation.

---

## Prerequisites

1. **[WPILib 2027 (`2027_alpha7`)](https://docs.wpilib.org/)** — includes WPILib VS Code and JDK 25.
2. **[Phoenix Tuner X](https://v6.docs.ctr-electronics.com/en/stable/docs/tuner/index.html)** — install from the Microsoft Store (Windows) or CTRE's documentation.

---

## Setup & Launch

1. **Download this project:**
   - Click **Code → Download ZIP** on GitHub and unzip it, **or** clone it:
     ```bash
     git clone https://github.com/6238/TuningLab.git
     ```
2. **Open in WPILib VS Code:**
   - Launch **WPILib VS Code** (the WPILib-installed version, not standard VS Code).
   - Go to **File → Open Folder** and select the `TuningLab` folder.
3. **Start the simulator:**
   - Click the **WPILib** icon in the top-right corner of VS Code and choose **Simulate Robot Code** (or run `./gradlew run` / `gradlew.bat run` in the terminal).
   - When the **WPILib Simulation GUI** opens, the `Tuning` opmode is already selected.
4. **Enable the robot:**
   - In the Sim GUI's **Robot State** window, click **Enable** whenever you want the motors to move.
5. **Connect Phoenix Tuner X:**
   - Open **Phoenix Tuner X**.
   - In the bottom corner, set the connection source/address to **`localhost`** (use Driver Station when connecting to a real robot).
   - Open **Devices** to inspect or rename motors, then open **Signal & Control** to add your motors, plot signals, and tune.

---

## Mechanisms

Every mechanism starts with all `Slot0` gains at `0` and `SensorToMechanismRatio` at `1.0`. Just like on a real robot, enter the gear ratio from CAD (shown on each mechanism's **New ...** window in the Sim GUI) under **Feedback → SensorToMechanismRatio** in Tuner.

| Mechanism | Leader ID | Follower ID | Default Ratio | Tuner Units | Control Mode |
| --- | --- | --- | --- | --- | --- |
| **Flywheel** | `10` | `11` *(set as Opposed Follower in Tuner)* | `1.00:1` | Wheel rotations per second | Velocity |
| **Elevator** | `20` | `21` *(follows leader in code)* | `5.00:1` | Drum rotations (`0` to `7.9`, 14 cm/rot) | Position / Motion Magic |
| **Arm** | `30` | None | `60.00:1` | Arm rotations (`0` = horizontal, `0.25` = straight up) | Position / Motion Magic |

---

## Testing Disturbances (Shoot Ball / Nudge)

Once a mechanism is holding a setpoint, press **Run** on its disturbance button in the Sim GUI (**Shoot ball**, **Push elevator up/down**, or **Push arm up/down**). The sim applies a disturbance and reports how the control loop responded:

- **Motor hit its current limit.** The loop is stiff enough to use all available current. Watch the recovery: a clean return is good; ringing means `kP` is too high (or `kD` is too low).
- **It gave way.** The mechanism moved too far before using full current. `kP` is likely too low.
- **It started shaking.** The disturbance triggered oscillation. `kP` is likely too high.
- **Already moving.** It wasn't settled before the disturbance. If it never settles, `kP` is too high.
- **Can't push any harder.** It's against a hard stop, or the current limit is stronger than the test push.

---

## Practicing on Random Mechanisms

Press **Run** on **New flywheel**, **New elevator**, or **New arm** in the Sim GUI to generate a new random plant. The window updates with its gear ratio and physical size (what you'd know from CAD), while friction and gear slop stay hidden.

> **Important:** After randomizing, **refresh configs in Phoenix Tuner X before changing anything**, otherwise Tuner may write back your old gains and gear ratio. Then enter the new gear ratio shown in the Sim GUI.

Restart the simulator at any time to restore the default mechanisms.

---

## Keeping Your Gains

Restarting the simulator resets `Slot0` gains back to zero because the robot code applies its own configs on boot. Just like on a real robot, copy your tuned gains into the `Slot0` lines in `src/main/java/first/robot/mechanisms/` if you want to save them.

---

## Troubleshooting & Development

- **Motors won't spin:** Make sure **Enable** is clicked in the Sim GUI and Phoenix Tuner X is connected to `localhost`.
- **Reset Sim GUI window layout:** Delete the `simgui*.json` files in the project root and restart the simulator.
- **Run unit tests:** `./gradlew test` (`gradlew.bat test` on Windows).
- **Run firmware integration tests:** `./gradlew integrationTest` (close the simulator first; takes ~2.5 minutes and verifies low, good, and high `kP` against simulated Talon FX firmware).
