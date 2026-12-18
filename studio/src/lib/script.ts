import type { ScriptChapter, TutorialScript } from "./types";

const tokenize = (text: string) =>
  text
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, " ")
    .trim()
    .split(/\s+/)
    .filter(Boolean);

const sentence = (id: string, text: string) => ({
  id,
  text,
  words: tokenize(text),
});

const chapter = (
  id: string,
  title: string,
  cue: string,
  lines: string[],
): ScriptChapter => ({
  id,
  title,
  cue,
  sentences: lines.map((text, i) => sentence(`${id}-${i + 1}`, text)),
});

export const flywheelScript: TutorialScript = {
  id: "flywheel",
  title: "Tuning a flywheel in TuningLab",
  chapters: [
    chapter("goal", "What tuned looks like", "Show the flywheel and empty Slot 0", [
      "This is TuningLab. You are going to tune a flywheel the same way you would on a robot: Phoenix Tuner, a real Talon FX control loop, and a process you can repeat.",
      "When this is done, we command a speed, the wheel goes there, and it stays there. Feedforward does most of the work. kP only cleans up.",
      "We will not guess PID first. That hides bad physics.",
    ]),
    chapter("setup", "Setup", "Enable, Tuner localhost, add Talon 10, plots", [
      "Run the robot sim and click Enable. The Tuning opmode is already selected.",
      "Phoenix Tuner, address localhost. Add Talon FX 10. That is the flywheel leader. Eleven follows it. You always command the leader.",
      "Open Signal and Control. I want voltage, velocity, and the velocity setpoint on the plot. Slot 0 is all zeros. Leave it that way until I say otherwise.",
    ]),
    chapter("ratio", "Gear ratio", "Type SensorToMechanismRatio 1", [
      "First number is not a gain. It is the gear ratio.",
      "CAD says one to one: one motor rotation per wheel rotation. Type that into Sensor To Mechanism Ratio. If this is wrong, kV is wrong, and the velocity you see is in the wrong units.",
      "On a real robot you get this from CAD, the same way. TuningLab prints it on the New flywheel button. Type it. Do not skip it.",
    ]),
    chapter("ks", "kS", "Voltage Out until the wheel just starts", [
      "kS is the voltage that beats static friction. It is not a preference. Measure it.",
      "Use Voltage Out. Not velocity control. Start at zero volts. Bump about five hundredths at a time.",
      "Watch the wheel. We want the voltage where it just starts to move. That is kS.",
      "Zero point one to zero point two volts is a common Kraken and gearbox range. If you are at half a volt and nothing moves, you are in the wrong control mode, or the robot is not enabled.",
      "Copy that voltage into Slot 0 kS. Put Voltage Out back at zero. Friction always opposes motion, so Phoenix will apply kS in the direction of the setpoint later.",
    ]),
    chapter("kv", "kV", "Set kV 0.12, Velocity Voltage, trim from cruise", [
      "kV is volts per rotation per second. It cancels back EMF, so the motor is not fighting its own speed.",
      "Do not start from zero. A Kraken X60 is about 0.12 volts per motor rotation per second. Multiply by the ratio we typed. One to one, so kV starts at 0.12.",
      "Apply that. kP stays zero. Switch to Velocity Voltage. Command a speed. Ten rotations per second is fine.",
      "If the wheel sits below the setpoint and never catches up, kV is low. If it sits above, kV is high. Change kV. Do not add kP to hide it.",
      "Try a second speed. If both speeds are low by the same fraction, kV. If it will not start but would spin if you bumped it, kS is low. If low speed is mushy and high speed is fine, that is also kS.",
      "Go back and forth only using that rule. When cruise matches at two speeds with kP still zero, feedforward is done. We are not tuning kA on a flywheel today.",
    ]),
    chapter("kp", "kP", "Raise kP until it vibrates, then half", [
      "kP is volts per rotation per second of error. It only has to fix what feedforward missed, plus disturbances like a ball.",
      "Raise kP until the velocity plot vibrates around the setpoint. Then cut that number in half.",
      "If you cannot get it to vibrate, feedforward is still wrong. Go back. Do not keep climbing kP.",
      "Command a few speeds. It should step and sit. A little overshoot is fine. Ringing that does not die is kP still too high.",
      "We are not using kI. A constant offset is almost always kS or kV.",
    ]),
    chapter("recap", "Recap", "Recipe, then New flywheel", [
      "Ratio, then kS from voltage, then kV from 0.12 times ratio, then trim kV from cruise, then kP until it shakes and cut in half.",
      "Press New flywheel when you want a different plant. Refresh configs in Tuner or you will write the old ratio back. Type the new ratio from the button. Gains are zero again. Same process.",
      "Next video is an elevator: gravity, two voltages for kS and kG, then kA on a profile.",
    ]),
  ],
};

export const scripts: Record<string, TutorialScript> = {
  flywheel: flywheelScript,
};

export const allSentences = (script: TutorialScript) =>
  script.chapters.flatMap((chapter) => chapter.sentences);

export const allWords = (script: TutorialScript) =>
  allSentences(script).flatMap((sentence) => sentence.words);
