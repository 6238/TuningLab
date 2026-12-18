package first.robot.sim;

import java.util.Locale;
import org.wpilib.tunable.ComplexTunable;
import org.wpilib.tunable.TunableConfig;
import org.wpilib.tunable.TunableOption;
import org.wpilib.tunable.TunableTable;
import org.wpilib.tunable.Tunables;

/**
 * A nudge button in the WPILib Sim GUI. It is published the way a dashboard command is, so the GUI
 * draws it as a Run/Cancel button with a line of text, which shows how the last nudge went.
 */
public final class NudgeButton implements ComplexTunable {
  private final MechanismSim sim;
  private final double direction;
  private final String unit;
  private final double unitsPerRotation;

  private String text = "Press Run to push";
  private boolean pushing;
  private int countAtStart;

  /**
   * Creates a button.
   *
   * @param sim mechanism to push
   * @param label button window title
   * @param direction +1 or -1
   * @param unit unit used to describe how far the mechanism moved
   * @param unitsPerRotation size of one output rotation (or rotation per second) in that unit
   */
  public NudgeButton(
      MechanismSim sim, String label, double direction, String unit, double unitsPerRotation) {
    this.sim = sim;
    this.direction = direction;
    this.unit = unit;
    this.unitsPerRotation = unitsPerRotation;
    Tunables.getTable("Nudge").publish(label, this);
  }

  @Override
  public String getTunableType() {
    return "Command";
  }

  @Override
  public void publishTunable(TunableTable table) {
    table.publishValue(
        "name",
        () -> text,
        value -> {},
        String.class,
        TunableConfig.of(TunableOption.IMMUTABLE, TunableOption.ALWAYS_GET));
    table.publishBoolean(
        "running",
        () -> pushing,
        this::setPushing,
        TunableConfig.of(TunableOption.ALWAYS_GET));
  }

  private void setPushing(boolean pressed) {
    if (pressed && !sim.state().nudging()) {
      if (!sim.gearRatioConfigured()) {
        text =
            String.format(
                Locale.ROOT,
                "Wrong gear ratio in Tuner!\nSet SensorToMechanismRatio to %.2f",
                sim.gearRatio());
        return;
      }
      countAtStart = sim.state().nudgeCount();
      sim.nudge(direction);
      pushing = true;
    } else if (!pressed && pushing) {
      sim.release();
      text = "Let go early";
      pushing = false;
    }
  }

  /** Reports progress and results. Call every robot loop. */
  public void update() {
    if (!pushing) {
      return;
    }
    var state = sim.state();
    if (state.nudgeCount() != countAtStart) {
      text = describe(state.lastNudge());
      pushing = false;
    } else if (!state.nudging()) {
      // The mechanism was swapped out mid-push.
      text = "Press Run to push";
      pushing = false;
    } else {
      text = String.format(Locale.ROOT, "Pushing: %.0f N", Math.abs(state.pushNewtons()));
    }
  }

  private String describe(Nudge.Result result) {
    String reason =
        switch (result.outcome()) {
          case MOTOR_AT_LIMIT -> "Motor hit its current limit";
          case MOVED_TOO_FAR -> "It gave way, kP may be too low";
          case STARTED_SHAKING -> "It started shaking, kP may be too high";
          case ALREADY_MOVING -> "Already moving (shaking? lower kP)";
          case MAX_FORCE -> "Can't push any harder";
        };
    return String.format(
        Locale.ROOT,
        "%s\nMoved %.1f %s, motor %.0f A, push %.0f N",
        reason,
        result.displacement() * unitsPerRotation,
        unit,
        result.amps(),
        result.forceNewtons());
  }
}
