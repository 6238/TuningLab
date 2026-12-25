package first.robot.sim;

import java.util.function.Supplier;
import org.wpilib.tunable.ComplexTunable;
import org.wpilib.tunable.TunableConfig;
import org.wpilib.tunable.TunableOption;
import org.wpilib.tunable.TunableTable;
import org.wpilib.tunable.Tunables;

/** A Sim GUI button that swaps in a new random mechanism to tune, and shows what it is. */
public final class RandomizeButton implements ComplexTunable {
  private final Supplier<String> randomize;
  private String text;

  /**
   * Creates a button.
   *
   * @param label button window title
   * @param description description of the mechanism at boot
   * @param randomize swaps in a new mechanism and returns its description
   */
  public RandomizeButton(String label, String description, Supplier<String> randomize) {
    this.randomize = randomize;
    text = description;
    Tunables.getTable("Randomize").publish(label, this);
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
        () -> false,
        pressed -> {
          if (pressed) {
            text = randomize.get() + "\nGains reset. Refresh Tuner, then set the new gear ratio!";
          }
        },
        TunableConfig.of(TunableOption.ALWAYS_GET));
  }
}
