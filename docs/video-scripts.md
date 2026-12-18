# TuningLab video scripts

Record **one OBS file for the whole flywheel pass** (pauses and fumbles are fine). Put it in `studio/public/raw/flywheel.mp4` and use TuningLab Studio for voiceover + cuts. Word-for-word lines below are for the teleprompter.

Spoken lines are in quotes. Stage directions are in brackets. Do not read the brackets.

**Layout:** Sim GUI (mechanisms + Enable) on the left, Phoenix Tuner X on the right. 1920×1080 crop. Hide everything else.

**Tuner, every video:** address `localhost`. Plot **Position**, **Velocity**, **Closed-Loop Reference**, **Motor Voltage**. Slot0 starts at zero.

**Kraken X60 kV** (FOC, motor rotations): about **0.12 V per motor rps**. After they type the ratio, Phoenix kV is in *mechanism* units:

`kV ≈ 0.12 × SensorToMechanismRatio`

**Do not** use Nudge in these videos. **Do not** use kI.

---

## One-page recipe (put on screen at the end of each video)

**Every mechanism**

1. Enable the sim. Tuner on `localhost`. Add the **leader**.
2. Type **SensorToMechanismRatio** from CAD (the New-mechanism text). Refresh configs first if you just randomized.
3. Slot0 = 0. Open-loop **Voltage Out** only while finding kS / kG.

**Velocity (flywheel)**

4. Raise voltage in ~0.05 V steps until the wheel *just* starts. That voltage is **kS**. (0.1–0.2 V is a sanity check, not the answer.)
5. Set **kV** to `0.12 × ratio`. Command **VelocityVoltage**, kP = 0. If cruise speed is low, raise kV; if high, lower kV. If it will not start, kS is low.
6. Raise **kP** until it vibrates, then cut in half.

**Position (elevator / arm)**

4. Voltage Out: raise until it creeps **up** (`V_up`). Lower until it creeps **down** (`V_down`).
   - `kG = (V_up + V_down) / 2`
   - `kS = (V_up − V_down) / 2`
   - Arm: do this at **horizontal** (0 rotations). Elevator: mid-travel. Then confirm it *holds* with kP = 0.
5. Set **kV** to `0.12 × ratio`. Motion Magic, kP = 0. Fix **cruise** error with kV. Do not touch kA yet.
6. Raise **kA** until accel/decel on the profile matches. Cruise already good → do not change kV.
7. Raise **kP** until it vibrates, then cut in half. Optional tiny **kD** if it still rings.

| Symptom (kP still 0) | Knob |
| --- | --- |
| Will not start / sticks | kS |
| Holds at one pose, sags at another | kG / GravityType / zero |
| Cruise is late or early at every speed | kV |
| Fine at high speed, mushy at low speed | kS |
| Accel/decel is late; cruise is fine | kA |

---

# Video 1 — Velocity: flywheel

**On-screen title:** Tuning a flywheel in TuningLab  
**Leader:** Talon FX **10** (follower 11). Units: wheel rotations per second.  
**Default CAD:** `1.00:1` (also on **New flywheel**).

### Ch 01 — What tuned looks like (~30 s)

"This is TuningLab. You are going to tune a flywheel the same way you would on a robot: Phoenix Tuner, a real Talon FX control loop, and a process you can repeat.

When this is done, we command a speed, the wheel goes there, and it stays there. Feedforward does most of the work. kP only cleans up.

We will not guess PID first. That hides bad physics."

[Show Sim GUI flywheel and Tuner empty Slot0.]

### Ch 02 — Setup (~45 s)

[Sim GUI: Enable. Tuner: localhost, add device 10. Signal and Control. Plots as above.]

"Run the robot sim and click Enable. The Tuning opmode is already selected.

Phoenix Tuner, address localhost. Add Talon FX 10. That is the flywheel leader. Eleven follows it. You always command the leader.

Open Signal and Control. I want voltage, velocity, and the velocity setpoint on the plot. Slot 0 is all zeros. Leave it that way until I say otherwise."

### Ch 03 — Gear ratio (~40 s)

[Configs → Feedback → SensorToMechanismRatio. Type 1. Apply.]

"First number is not a gain. It is the gear ratio.

CAD says one to one: one motor rotation per wheel rotation. Type that into Sensor To Mechanism Ratio. If this is wrong, kV is wrong, and the velocity you see is in the wrong units.

On a real robot you get this from CAD, the same way. TuningLab prints it on the New flywheel button. Type it. Do not skip it."

### Ch 04 — kS (~90 s)

[Control: Voltage Out. Start at 0. Step 0.05 V. Watch the wheel and the velocity plot. When it just ticks, copy that voltage into Slot0 kS. Set voltage back to 0. Apply kS.]

"kS is the voltage that beats static friction. It is not a preference. Measure it.

Use Voltage Out. Not velocity control. Start at zero volts. Bump about five hundredths at a time.

Watch the wheel. We want the voltage where it *just* starts to move. That is kS.

Zero point one to zero point two volts is a common Kraken-and-gearbox range. If you are at half a volt and nothing moves, you are in the wrong control mode, or the robot is not enabled.

Copy that voltage into Slot 0 kS. Put Voltage Out back at zero. Friction always opposes motion, so Phoenix will apply kS in the direction of the setpoint later."

### Ch 05 — kV (~2 min)

[Slot0 kV = 0.12 × 1 = 0.12. Apply. Control: VelocityVoltage, kP still 0. Command 10 rps, then 20, then 50. Watch velocity vs setpoint at cruise.]

"kV is volts per rotation per second. It cancels back-EMF, so the motor is not fighting its own speed.

Do not start from zero. A Kraken X60 is about 0.12 volts per motor rotation per second. Multiply by the ratio we typed. One to one, so kV starts at 0.12.

Apply that. kP stays zero. Switch to Velocity Voltage. Command a speed. Ten rotations per second is fine.

If the wheel sits *below* the setpoint and never catches up, kV is low. If it sits *above*, kV is high. Change kV. Do not add kP to hide it.

Try a second speed. If both speeds are low by the same fraction, kV. If it will not start but would spin if you bumped it, kS is low. If low speed is mushy and high speed is fine, that is also kS.

Go back and forth only using that rule. When cruise matches at two speeds with kP still zero, feedforward is done. We are not tuning kA on a flywheel today."

### Ch 06 — kP (~75 s)

[Raise kP until the velocity plot oscillates. Read the value. Type half of it. Command a step 0 → 20 → 50.]

"kP is volts per rotation-per-second of error. It only has to fix what feedforward missed, plus disturbances like a ball.

Raise kP until the velocity plot vibrates around the setpoint. Then cut that number in half.

If you cannot get it to vibrate, feedforward is still wrong. Go back. Do not keep climbing kP.

Command a few speeds. It should step and sit. A little overshoot is fine. Ringing that does not die is kP still too high.

We are not using kI. A constant offset is almost always kS or kV."

### Ch 07 — Recap and homework (~40 s)

[Flash the one-page velocity recipe. Optionally: New flywheel, say they must Refresh configs and type the new ratio.]

"Ratio, then kS from voltage, then kV from 0.12 times ratio, then trim kV from cruise, then kP until it shakes and cut in half.

Press New flywheel when you want a different plant. Refresh configs in Tuner or you will write the old ratio back. Type the new ratio from the button. Gains are zero again. Same process.

Next video is an elevator: gravity, two voltages for kS and kG, then kA on a profile."

---

# Video 2 — Position: elevator

**On-screen title:** Tuning an elevator in TuningLab  
**Leader:** Talon FX **20** (follower 21). Units: drum rotations, about 0 to 7.9.  
**Default CAD:** `5.0:1`. GravityType: **Elevator_Static**.  
**Motion Magic already in code:** cruise 10 rps, accel 40.

### Ch 01 — What tuned looks like (~30 s)

"Same lab, elevator this time. Position, with gravity.

When this is done, we command a height, it follows a Motion Magic profile, and it holds. kP is not what holds it up. kG is.

If you skip feedforward and crank kP, it will look OK at one height and fail at every other height."

### Ch 02 — Setup and ratio (~50 s)

[Enable. Add device 20. Feedback ratio **5**. Slot0 GravityType Elevator Static. Soft limits already in code.]

"Enable. Tuner, Talon 20. Units are drum rotations. Fourteen centimeters a turn, roughly zero to eight.

CAD says 5 to 1. Type 5 into Sensor To Mechanism Ratio.

In Slot 0, Gravity Type is Elevator Static. That means kG is a constant voltage, same at every height. If this is set to Arm Cosine, your elevator will never make sense."

### Ch 03 — kS and kG (~2 min)

[Voltage Out. Mid-travel if you can nudge it there with a small voltage, or start from the bottom carefully. Raise until it creeps up. Write V_up. Lower until it creeps down. Write V_down. Compute. Apply kS and kG. Voltage 0.]

"Measure gravity and friction together. One knob cannot separate them.

Voltage Out, kP zero. Mid-travel is best so you are not sitting on a hard stop.

Raise voltage slowly until the carriage *just* creeps up. Write that down. That is V up.

Now lower the voltage until it *just* creeps down. That is V down. Down can still be a positive number: gravity is already pulling.

kG is the average: V up plus V down, over two. That is the voltage that holds against weight.

kS is half the difference: V up minus V down, over two. That is friction.

Put both in Slot 0. Set voltage back to zero.

Sanity check: kS is usually around a tenth to a few tenths of a volt. kG depends on mass and gearing. If kS comes out negative, you swapped up and down."

### Ch 04 — Prove the hold (~40 s)

[Voltage Out 0, gains kS kG only. Or a Position/MM request at 0 kP — actually with kP=0 PositionVoltage may still apply kG+kS. Best: command Motion Magic or Position with kP=0 at two heights, or just enable with kG and see. With kP=0, they need a control request that applies feedforward. Motion Magic or PositionVoltage with kP=0 applies kG (and kS based on sign).]

"Prove it. kP still zero. Command a position with Motion Magic, or Position Voltage, so Slot 0 actually runs.

It should hold at the bottom, in the middle, and near the top. If it holds in one place and sags in another, kG is wrong, or Gravity Type is wrong. If it creeps the same way at every height, kS.

Do not add kP until this is boring."

### Ch 05 — kV (~90 s)

[kV = 0.12 × 5 = 0.60. MM move. Watch the cruise portion of the profile, not the corners.]

"kV is still 0.12 times the ratio. Five to one, so 0.60 volts per drum rotation per second.

Motion Magic is already configured: cruise 10, accel 40. Command a move from low to high.

Ignore the corners for a minute. Look at the middle of the move, where speed is constant. If we lag the profile there, kV is low. If we run ahead, kV is high.

Same rule as the flywheel. Two different distances. Cruise tells you kV. Corners are next."

### Ch 06 — kA (~75 s)

[Raise kA until the accel and decel of position/velocity match the reference. Do not retune kV if cruise is still good.]

"kA is volts per rotation per second squared. It is inertia. You only see it while speeding up or slowing down.

If the profile is late on the way *into* cruise and late on the way *out*, and cruise itself is fine, raise kA.

If you change kA and the cruise error gets worse, you were using kA to hide kV. Put kA back and fix kV.

When the velocity plot follows the trapezoid, including the ramps, stop."

### Ch 07 — kP (~60 s)

[MM between two setpoints. Raise kP until it buzzes, then half.]

"Now kP. Stay on Motion Magic. That is the request you will actually use. Do not tune kP on a huge step in Position Voltage. You will pick the wrong number.

Raise kP until it vibrates at the setpoint, then cut it in half.

It should follow the profile and sit still. If it always stops short, that is kS or kG, not kI. We are not using kI.

If it still rings after half kP, a little kD is allowed. If kD makes it buzz noisily, you went too far."

### Ch 08 — Recap (~30 s)

"Ratio and gravity type, two voltages for kS and kG, hold with kP at zero, kV from 0.12 times ratio then cruise, kA on the ramps, kP until it shakes, half.

New elevator, refresh Tuner, type the new ratio. Friction is hidden. Same process.

Last video is the arm. Same recipe, but kG is cosine, so we measure it at horizontal."

---

# Video 3 — Position: arm

**On-screen title:** Tuning an arm in TuningLab  
**Leader:** Talon FX **30**. Units: arm rotations. **0 is horizontal, 0.25 is straight up.**  
**Default CAD:** `60:1`. GravityType: **Arm_Cosine**. Rest: −0.125 (below horizontal).  
**Motion Magic already in code:** cruise 1 rps, accel 4.  
**kV seed:** 0.12 × 60 = **7.2**.

### Ch 01 — What is different (~40 s)

"The elevator used a constant kG. An arm does not. Gravity is worst at horizontal and nearly zero straight up.

Phoenix Arm Cosine expects kG to mean: the voltage that holds the arm **horizontal**. Position zero in this lab is horizontal. Straight up is 0.25 rotations.

If you measure kG at the rest stop, below horizontal, the number will be wrong at every other angle."

### Ch 02 — Setup and ratio (~40 s)

[Device 30. Ratio **60**. GravityType Arm Cosine.]

"Talon 30. CAD: 60 to 1. Type 60 into Sensor To Mechanism Ratio.

Slot 0 Gravity Type: Arm Cosine. Not Elevator Static. Mix those up and you will chase kG all afternoon."

### Ch 03 — Get to horizontal, then kS and kG (~2 min)

[Arm starts at −0.125. Use Voltage Out carefully to creep up to 0. Then the two-voltage solve *at 0*.]

"The arm boots on the lower stop, below horizontal. Use Voltage Out and creep up until position is about zero. That is horizontal. Do the measurement there, not on the stop.

Same two voltages as the elevator. Raise until it just creeps up. Lower until it just creeps down.

kG is the average. kS is half the difference. Apply both. Voltage back to zero.

kG will be larger than the elevator's. Sixty to one and a long arm. If you get a tiny kG, you are not at horizontal, or Gravity Type is wrong."

### Ch 04 — Prove cosine (~50 s)

[kP = 0. Hold at 0, then command ~0.15, then near 0.25. Should hold with kG+kS only.]

"kP still zero. Hold horizontal. Then command a steeper angle. Then near vertical.

It should hold at all of them, with *the same* kG. Cosine does the scaling.

If it holds at horizontal and falls at 45 degrees, Gravity Type is not Arm Cosine, or position zero is not horizontal. If it creeps the same way everywhere, kS."

### Ch 05 — kV and kA (~2 min)

[kV = 7.2. MM cruise is 1 rps, so kV×cruise ≈ 7.2 V before kS/kG/kA. Watch saturation. Trim cruise error with kV, corners with kA.]

"kV is 0.12 times 60. That is 7.2 volts per arm rotation per second.

That looks huge because one arm rotation per second is very fast. Motion Magic cruise in this lab is 1 rotation per second, so kV alone is already about 7 volts. Leave headroom for kS, kG, and kA. If you are saturating at 12 volts, slow the profile before you blame kP.

Motion Magic move. Cruise error is kV. Ramp error is kA. Same table as the elevator. Do not mix them."

### Ch 06 — kP (~45 s)

"Motion Magic between two safe angles. Raise kP until it vibrates, cut in half.

An arm with slop will not be as tight as the elevator. If you need a giant kP to hold, kG is wrong.

Optional kD if it rings. No kI."

### Ch 07 — Recap (~35 s)

"You now have one process for everything in this lab.

Type the ratio. Measure kS, and kG if there is gravity. Seed kV from the motor, trim from cruise. kA from the ramps. kP until it shakes, then half.

Flywheel: no kG, no kA. Elevator: kG constant, measure anywhere off a stop. Arm: kG at horizontal, Arm Cosine, then prove other angles.

New arm when you are ready. Refresh Tuner. Type the ratio. Do not copy yesterday's gains."

---

## Recording cheat sheet

| File | Video | Chapter |
| --- | --- | --- |
| `v1-01-goal.mp4` | Flywheel | 01 |
| `v1-02-setup.mp4` | Flywheel | 02 |
| `v1-03-ratio.mp4` | Flywheel | 03 |
| `v1-04-ks.mp4` | Flywheel | 04 |
| `v1-05-kv.mp4` | Flywheel | 05 |
| `v1-06-kp.mp4` | Flywheel | 06 |
| `v1-07-recap.mp4` | Flywheel | 07 |
| `v2-01` … `v2-08` | Elevator | same idea |
| `v3-01` … `v3-07` | Arm | same idea |

Concat per video when the chapters are good. I can stitch named files with ffmpeg; I cannot make the zooms for you.
